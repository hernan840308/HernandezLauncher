package com.hernandez.carlauncher;

import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.media.AudioManager;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSession;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.KeyEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Controla la radio nativa sin depender del APK del fabricante.
 *
 * Orden de mando (modo automático):
 *   1. Servicio HCN/Hengchen (pantallas Essgoo/Hiword con Android 15): lectura
 *      directa de frecuencia y RDS por Binder, y botones por MEDIA_BUTTON al
 *      paquete com.hcn.autoradio.
 *   2. Acción "siguiente/anterior" de la notificación de la radio (PendingIntent
 *      del propio fabricante; funciona con la FM de MediaTek aunque su servicio
 *      no sea exportado).
 *   3. MediaSession de la radio.
 *   4. Intent explícito al FmService de MTK (solo si el servicio lo permite).
 *   5. Teclas multimedia del sistema.
 *
 * La tarjeta se actualiza de forma optimista al pulsar: la frecuencia se
 * adelanta 0,1 MHz (o 10 kHz en AM) y el indicador "EN VIVO" cambia al instante;
 * después se reconcilia con los metadatos reales.
 */
public final class RadioController {

    private static final String TAG = "HernandezRadio";

    public interface Listener {
        void onRadioChanged();
    }

    private final Context context;
    private final Listener listener;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final RadioState state = new RadioState();

    private MediaSessionManager sessionManager;
    private MediaController controller;
    private MediaSession.Token controllerToken;
    private ComponentName listenerComponent;
    private MediaSessionManager.OnActiveSessionsChangedListener sessionsListener;
    private HcnRadio hcn;
    private boolean hcnActive;
    private boolean hcnConnected;
    private String configuredPkg = "";
    private long lastCommandAt;
    private long pendingUntil;
    private boolean started;

    private final HcnRadio.Listener hcnListener = new HcnRadio.Listener() {
        @Override public void onHcnState(HcnRadio.State s) {
            applyHcn(s);
        }

        @Override public void onHcnConnection(boolean connected) {
            hcnConnected = connected;
            if (!connected) {
                hcnActive = false;
                refreshSessions(true);
                refreshFromNotification();
                notifyChanged();
            }
        }
    };

    private final Runnable poll = new Runnable() {
        @Override public void run() {
            if (!started) return;
            expirePending();
            refreshSessions(false);
            refreshFromNotification();
            main.postDelayed(this, 1200L);
        }
    };

    private final MediaController.Callback controllerCallback = new MediaController.Callback() {
        @Override public void onMetadataChanged(MediaMetadata metadata) {
            applyController();
        }

        @Override public void onPlaybackStateChanged(PlaybackState playbackState) {
            applyController();
        }

        @Override public void onSessionDestroyed() {
            detachController();
            notifyChanged();
        }
    };

    public RadioController(Context context, Listener listener) {
        this.context = context.getApplicationContext();
        this.listener = listener;
        this.configuredPkg = Prefs.radioPkg(this.context);
    }

    public void start() {
        if (started) return;
        started = true;
        configuredPkg = Prefs.radioPkg(context);
        listenerComponent = new ComponentName(context, WazeNotificationService.class);
        updateHcnBackend();
        if (NotificationStore.isListenerEnabled(context)) {
            try {
                sessionManager = (MediaSessionManager)
                        context.getSystemService(Context.MEDIA_SESSION_SERVICE);
                if (sessionManager != null) {
                    sessionsListener = new MediaSessionManager.OnActiveSessionsChangedListener() {
                        @Override public void onActiveSessionsChanged(
                                List<MediaController> controllers) {
                            chooseController(controllers);
                        }
                    };
                    sessionManager.addOnActiveSessionsChangedListener(
                            sessionsListener, listenerComponent);
                }
            } catch (Throwable t) {
                Log.i(TAG, "Sin acceso a MediaSession: " + t.getMessage());
            }
        }
        refreshSessions(true);
        refreshFromNotification();
        main.postDelayed(poll, 1200L);
    }

    public void stop() {
        started = false;
        main.removeCallbacks(poll);
        detachController();
        if (hcn != null) {
            hcn.stop();
            hcn = null;
        }
        hcnActive = false;
        hcnConnected = false;
        if (sessionManager != null && sessionsListener != null) {
            try {
                sessionManager.removeOnActiveSessionsChangedListener(sessionsListener);
            } catch (Throwable ignored) {
            }
        }
        sessionsListener = null;
        sessionManager = null;
    }

    private void updateHcnBackend() {
        boolean want = started && HcnRadio.isAvailable(context)
                && (configuredPkg.length() == 0
                    || configuredPkg.equals(HcnRadio.PACKAGE)
                    || configuredPkg.equals("com.hcn.radio"));
        if (want && hcn == null) {
            hcn = new HcnRadio(context, hcnListener);
            hcn.start();
        } else if (!want && hcn != null) {
            hcn.stop();
            hcn = null;
            hcnActive = false;
            hcnConnected = false;
        }
    }

    private boolean useHcn() {
        // Aunque el Binder aún no esté conectado, los MEDIA_BUTTON al paquete HCN
        // funcionan; es el mismo canal que usa la app de radio del fabricante.
        return hcn != null;
    }

    public String hcnDiagnostic() {
        if (!HcnRadio.isAvailable(context)) return "No instalada";
        if (hcn == null) return "Detectada · desactivada";
        return hcn.describe();
    }

    public RadioState getState() {
        return state.copy();
    }

    public void refresh() {
        String pref = Prefs.radioPkg(context);
        if (!pref.equals(configuredPkg)) {
            configuredPkg = pref;
            updateHcnBackend();
        }
        expirePending();
        if (hcn != null) hcn.refresh();
        refreshSessions(true);
        refreshFromNotification();
    }

    public void setConfiguredPackage(String pkg) {
        configuredPkg = pkg == null ? "" : pkg;
        detachController();
        updateHcnBackend();
        refreshSessions(true);
        refreshFromNotification();
    }

    public void next() {
        skip(1);
    }

    public void previous() {
        skip(-1);
    }

    public void togglePlay() {
        boolean target = !state.playing;
        state.playing = target;
        state.pending = false;
        state.available = true;
        state.updatedAt = System.currentTimeMillis();
        notifyChanged();
        if (useHcn()) {
            hcn.togglePlay();
        } else {
            executePlayPause();
        }
    }

    public void openRadio() {
        try {
            Intent intent = null;
            String activity = Prefs.radioActivity(context);
            if (activity != null && activity.contains("/")) {
                String[] parts = activity.split("/");
                String cls = parts[1];
                if (cls.startsWith(".")) cls = parts[0] + cls;
                intent = new Intent(Intent.ACTION_MAIN)
                        .setComponent(new ComponentName(parts[0], cls));
            }
            String pkg = Prefs.radioPkg(context);
            if (intent == null && pkg != null && pkg.length() > 0) {
                intent = context.getPackageManager().getLaunchIntentForPackage(pkg);
            }
            if (intent == null) {
                String hcnPkg = HcnRadio.installedPackage(context);
                if (hcnPkg != null) {
                    intent = context.getPackageManager().getLaunchIntentForPackage(hcnPkg);
                }
            }
            if (intent == null) {
                intent = new Intent(Intent.ACTION_MAIN)
                        .addCategory(Intent.CATEGORY_APP_MUSIC);
            }
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
        } catch (Throwable t) {
            Log.w(TAG, "No se pudo abrir la radio: " + t.getMessage());
        }
    }

    // ------------------------------------------------------------- estado

    private void skip(int direction) {
        long now = System.currentTimeMillis();
        lastCommandAt = now;
        pendingUntil = now + 3500L;
        state.available = true;
        state.playing = true;
        state.pending = true;
        state.pendingUntil = pendingUntil;
        if (useHcn()) {
            // HCN informa la frecuencia real por callback; no inventamos una
            // frecuencia que podría ser otra emisora. Se limpia frecuencia y
            // nombre viejos al instante para no mostrar la emisora anterior.
            state.frequency = -1;
            state.band = "";
            state.station = "Buscando emisora…";
            state.detail = "Sintonizando la radio";
            state.updatedAt = now;
            notifyChanged();
            if (direction > 0) hcn.next();
            else hcn.previous();
            return;
        }
        if (state.frequency > 0 && !state.online) {
            double next = RadioMeta.step(state.frequency, direction);
            if (next > 0) {
                state.frequency = next;
                state.band = RadioMeta.band(next);
            }
            state.station = "";
            state.detail = "Cambiando de emisora…";
        } else {
            state.detail = direction > 0 ? "Siguiente emisora…" : "Emisora anterior…";
        }
        state.updatedAt = now;
        notifyChanged();
        executeSkip(direction);
        scheduleReconcile();
    }

    private void applyHcn(HcnRadio.State s) {
        if (!started || s == null || !s.connected) return;
        hcnActive = true;
        hcnConnected = true;
        boolean changed = false;
        if (s.frequency > 0 && !s.seeking) {
            if (Math.abs(s.frequency - state.frequency) > 0.001) {
                state.frequency = s.frequency;
                changed = true;
            }
            String band = s.fm ? "FM" : "AM";
            if (!band.equals(state.band)) {
                state.band = band;
                changed = true;
            }
            state.online = false;
        }
        if (s.station.length() > 0) {
            if (!s.station.equals(state.station)) {
                state.station = s.station;
                changed = true;
            }
        } else if (s.seeking) {
            if (!"Buscando emisora…".equals(state.station)) {
                state.station = "Buscando emisora…";
                changed = true;
            }
        } else if (!"".equals(state.station)) {
            state.station = "";
            changed = true;
        }
        if (state.playing != s.playing) {
            state.playing = s.playing;
            changed = true;
        }
        if (state.pending != s.seeking) {
            state.pending = s.seeking;
            changed = true;
        }
        String detail = s.seeking ? "Esperando frecuencia y RDS"
                : (s.station.length() > 0 ? "RDS · Radio HCN" : "Esperando RDS…");
        if (!detail.equals(state.detail)) {
            state.detail = detail;
            changed = true;
        }
        if (!state.available) {
            state.available = true;
            changed = true;
        }
        state.pkg = "com.hcn.autoradio";
        state.updatedAt = System.currentTimeMillis();
        if (changed) notifyChanged();
    }

    private void scheduleReconcile() {
        for (long delay : new long[]{250L, 800L, 1600L, 3000L}) {
            main.postDelayed(new Runnable() {
                @Override public void run() {
                    if (!started) return;
                    refreshSessions(false);
                    refreshFromNotification();
                }
            }, delay);
        }
    }

    private void expirePending() {
        if (state.pending && System.currentTimeMillis() > pendingUntil) {
            state.pending = false;
            if (useHcn() && !hcnConnected && state.frequency <= 0) {
                state.detail = "Radio HCN sin conexión";
            }
            notifyChanged();
        }
    }

    private void applyController() {
        if (hcnActive) return;
        MediaController c = controller;
        if (c == null) return;
        MediaMetadata md = null;
        PlaybackState ps = null;
        try {
            md = c.getMetadata();
            ps = c.getPlaybackState();
        } catch (Throwable ignored) {
        }

        String title = "";
        String artist = "";
        String album = "";
        String display = "";
        if (md != null) {
            title = text(md.getString(MediaMetadata.METADATA_KEY_TITLE));
            artist = text(md.getString(MediaMetadata.METADATA_KEY_ARTIST));
            album = text(md.getString(MediaMetadata.METADATA_KEY_ALBUM));
            display = text(md.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE));
        }
        String pkg = "";
        try {
            pkg = c.getPackageName();
        } catch (Throwable ignored) {
        }
        double frequency = RadioMeta.findFrequency(display, title, album, artist);
        String name = pickName(title, artist, album, display);
        String detail = pickDetail(name, title, artist, album, display);
        boolean online = looksOnline(pkg, title, artist, album, display);
        boolean playing = state.playing;
        boolean knownPlaying = false;
        if (ps != null) {
            int psState = ps.getState();
            if (psState == PlaybackState.STATE_PLAYING) {
                playing = true;
                knownPlaying = true;
            } else if (psState == PlaybackState.STATE_PAUSED
                    || psState == PlaybackState.STATE_STOPPED
                    || psState == PlaybackState.STATE_NONE) {
                playing = false;
                knownPlaying = true;
            }
        }
        applyValues(pkg, frequency, name, detail, playing, knownPlaying, online,
                System.currentTimeMillis());
    }

    private void applyValues(String pkg, double frequency, String name, String detail,
                             boolean playing, boolean knownPlaying, boolean online,
                             long sourceAt) {
        long now = System.currentTimeMillis();
        boolean stale = state.pending && sourceAt > 0 && sourceAt < lastCommandAt;
        boolean changed = false;

        if (pkg != null && pkg.length() > 0 && !pkg.equals(state.pkg)) {
            state.pkg = pkg;
            changed = true;
        }
        if (!stale) {
            if (frequency > 0) {
                if (Math.abs(frequency - state.frequency) > 0.001) {
                    state.frequency = frequency;
                    changed = true;
                }
                String band = RadioMeta.band(frequency);
                if (!band.equals(state.band)) {
                    state.band = band;
                    changed = true;
                }
                if (state.online) {
                    state.online = false;
                    changed = true;
                }
            }
            if (name != null && name.length() > 0 && !name.equals(state.station)) {
                state.station = name;
                changed = true;
            }
            if (detail != null && !detail.equals(state.detail)) {
                state.detail = detail;
                changed = true;
            }
            if (online != state.online) {
                state.online = online;
                changed = true;
            }
        }
        if (knownPlaying && playing != state.playing) {
            state.playing = playing;
            changed = true;
        } else if (!knownPlaying && state.pending) {
            // La radio sigue sonando mientras busca; mantener el indicador vivo.
            if (!state.playing) {
                state.playing = true;
                changed = true;
            }
        }
        if (!state.available) {
            state.available = true;
            changed = true;
        }
        state.updatedAt = now;
        if (state.pending && !stale) {
            state.pending = false;
            changed = true;
        }
        if (changed) notifyChanged();
    }

    private void refreshSessions(boolean force) {
        if (!NotificationStore.isListenerEnabled(context)) {
            detachController();
            return;
        }
        if (sessionManager == null) {
            try {
                sessionManager = (MediaSessionManager)
                        context.getSystemService(Context.MEDIA_SESSION_SERVICE);
                if (sessionManager != null && sessionsListener == null) {
                    sessionsListener = new MediaSessionManager.OnActiveSessionsChangedListener() {
                        @Override public void onActiveSessionsChanged(
                                List<MediaController> controllers) {
                            chooseController(controllers);
                        }
                    };
                    sessionManager.addOnActiveSessionsChangedListener(
                            sessionsListener, listenerComponent);
                }
            } catch (Throwable t) {
                return;
            }
        }
        if (sessionManager == null) return;
        try {
            chooseController(sessionManager.getActiveSessions(listenerComponent));
        } catch (Throwable t) {
            if (force) Log.i(TAG, "getActiveSessions: " + t.getMessage());
        }
    }

    private void chooseController(List<MediaController> controllers) {
        if (controllers == null || controllers.isEmpty()) {
            detachController();
            return;
        }
        MediaController best = null;
        int bestScore = -1;
        String pref = configuredPkg;
        for (MediaController c : controllers) {
            if (c == null) continue;
            String pkg;
            try {
                pkg = c.getPackageName();
            } catch (Throwable t) {
                continue;
            }
            int score = 0;
            if (pref != null && pref.length() > 0 && pref.equals(pkg)) score += 100;
            if (RadioMeta.looksLikeRadio(pkg, null)) score += 60;
            if (hasSkipActions(c)) score += 12;
            MediaMetadata md = null;
            try {
                md = c.getMetadata();
            } catch (Throwable ignored) {
            }
            if (md != null) {
                String all = text(md.getString(MediaMetadata.METADATA_KEY_TITLE)) + " "
                        + text(md.getString(MediaMetadata.METADATA_KEY_ARTIST)) + " "
                        + text(md.getString(MediaMetadata.METADATA_KEY_ALBUM));
                if (RadioMeta.findFrequency(all) > 0) score += 35;
                if (all.toLowerCase(Locale.ROOT).contains("fm")) score += 8;
            }
            if (score > bestScore) {
                bestScore = score;
                best = c;
            }
        }
        if (best == null || bestScore <= 0) {
            if (controller == null) return;
        }
        MediaSession.Token token = null;
        try {
            token = best == null ? null : best.getSessionToken();
        } catch (Throwable ignored) {
        }
        boolean same = controller != null && token != null && controllerToken != null
                && (token.equals(controllerToken)
                    || token.toString().equals(controllerToken.toString()));
        if (same) {
            // getActiveSessions devuelve instancias nuevas; no reenganchar la misma sesión.
            return;
        }
        detachController();
        controller = best;
        controllerToken = token;
        if (best != null) {
            try {
                best.registerCallback(controllerCallback, main);
            } catch (Throwable ignored) {
            }
            applyController();
        }
    }

    private boolean hasSkipActions(MediaController c) {
        try {
            PlaybackState ps = c.getPlaybackState();
            if (ps == null) return false;
            long a = ps.getActions();
            return (a & (PlaybackState.ACTION_SKIP_TO_NEXT
                    | PlaybackState.ACTION_SKIP_TO_PREVIOUS)) != 0;
        } catch (Throwable t) {
            return false;
        }
    }

    private void detachController() {
        MediaController old = controller;
        controller = null;
        controllerToken = null;
        if (old != null) {
            try {
                old.unregisterCallback(controllerCallback);
            } catch (Throwable ignored) {
            }
        }
    }

    private void refreshFromNotification() {
        if (hcnActive) return;
        NotificationStore.Snapshot snap = NotificationStore.getRadio();
        if (snap == null) return;
        String pref = configuredPkg;
        boolean matches = pref != null && pref.length() > 0
                ? pref.equals(snap.pkg)
                : RadioMeta.looksLikeRadio(snap.pkg, null);
        if (!matches) return;

        String[] texts = new String[]{snap.title, snap.text, snap.bigText, snap.subText};
        double frequency = RadioMeta.findFrequency(texts);
        String name = pickName(snap.title, snap.text, snap.bigText, snap.subText);
        String detail = pickDetail(name, snap.title, snap.text, snap.bigText, snap.subText);
        boolean online = looksOnline(snap.pkg, texts);
        Boolean actionPlaying = playingFromActions(snap);
        boolean knownPlaying = actionPlaying != null;
        boolean playing = knownPlaying ? actionPlaying : snap.ongoing;
        applyValues(snap.pkg, frequency, name, detail, playing, knownPlaying, online,
                snap.capturedAt);
    }

    private Boolean playingFromActions(NotificationStore.Snapshot snap) {
        if (snap == null || snap.actions.isEmpty()) return null;
        for (NotificationStore.Action a : snap.actions) {
            String label = a.label == null ? "" : a.label.toLowerCase(Locale.ROOT);
            if (label.contains("pause") || label.contains("pausa")
                    || label.contains("detener") || label.contains("stop")) {
                return Boolean.TRUE;
            }
            if (label.contains("play") || label.contains("reproducir")) {
                return Boolean.FALSE;
            }
        }
        return null;
    }

    private void notifyChanged() {
        if (listener == null) return;
        main.post(new Runnable() {
            @Override public void run() {
                try {
                    listener.onRadioChanged();
                } catch (Throwable ignored) {
                }
            }
        });
    }

    // ------------------------------------------------------------- comandos

    private void executeSkip(int direction) {
        int mode = Prefs.radioMode(context);
        NotificationStore.Snapshot snap = NotificationStore.getRadio();
        String pref = configuredPkg;
        boolean snapMatches = snap != null && (pref != null && pref.length() > 0
                ? pref.equals(snap.pkg)
                : RadioMeta.looksLikeRadio(snap.pkg, null));

        if (mode != Prefs.RADIO_MODE_MEDIA && snapMatches) {
            PendingIntent pi = NotificationStore.findAction(snap, direction);
            if (pi != null && send(pi)) {
                Log.i(TAG, "skip por acción de notificación");
                return;
            }
        }
        if (mode == Prefs.RADIO_MODE_NOTIFICATION) {
            Log.i(TAG, "modo notificación sin acción disponible");
            return;
        }

        if (controller != null && mode != Prefs.RADIO_MODE_NOTIFICATION) {
            try {
                PlaybackState ps = controller.getPlaybackState();
                long wanted = direction > 0 ? PlaybackState.ACTION_SKIP_TO_NEXT
                        : PlaybackState.ACTION_SKIP_TO_PREVIOUS;
                if (ps == null || (ps.getActions() & wanted) != 0) {
                    MediaController.TransportControls tc = controller.getTransportControls();
                    if (direction > 0) tc.skipToNext();
                    else tc.skipToPrevious();
                    Log.i(TAG, "skip por MediaSession");
                    return;
                }
            } catch (Throwable t) {
                Log.i(TAG, "MediaSession rechazó skip: " + t.getMessage());
            }
        }

        if (snapMatches && tryMtkService(snap.pkg, direction)) {
            Log.i(TAG, "skip por FmService");
            return;
        }
        if (pref != null && pref.length() > 0 && tryMtkService(pref, direction)) {
            Log.i(TAG, "skip por FmService configurado");
            return;
        }

        dispatchMediaKey(direction > 0
                ? KeyEvent.KEYCODE_MEDIA_NEXT : KeyEvent.KEYCODE_MEDIA_PREVIOUS);
    }

    private void executePlayPause() {
        NotificationStore.Snapshot snap = NotificationStore.getRadio();
        String pref = configuredPkg;
        boolean snapMatches = snap != null && (pref != null && pref.length() > 0
                ? pref.equals(snap.pkg)
                : RadioMeta.looksLikeRadio(snap.pkg, null));
        if (snapMatches) {
            PendingIntent pi = NotificationStore.findPlayPauseAction(snap);
            if (pi != null && send(pi)) return;
        }
        if (controller != null) {
            try {
                PlaybackState ps = controller.getPlaybackState();
                long wanted = PlaybackState.ACTION_PLAY_PAUSE
                        | PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE;
                if (ps == null || (ps.getActions() & wanted) != 0) {
                    MediaController.TransportControls tc = controller.getTransportControls();
                    if (state.playing) tc.play(); else tc.pause();
                    return;
                }
            } catch (Throwable ignored) {
            }
        }
        dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE);
    }

    private boolean tryMtkService(String pkg, int direction) {
        if (pkg == null || pkg.length() == 0) return false;
        String[] actions = direction > 0
                ? new String[]{"fmradio.seek.next", "com.medaitek.fmradio.seek.next"}
                : new String[]{"fmradio.seek.previous", "com.medaitek.fmradio.seek.previous"};
        String[] classes = new String[]{".FmService", ".FMRadioService"};
        for (String cls : classes) {
            for (String action : actions) {
                try {
                    Intent i = new Intent(action).setComponent(new ComponentName(pkg, pkg + cls));
                    context.startService(i);
                    return true;
                } catch (Throwable ignored) {
                }
            }
        }
        return false;
    }

    private boolean send(PendingIntent pi) {
        try {
            pi.send();
            return true;
        } catch (Throwable t) {
            Log.i(TAG, "PendingIntent: " + t.getMessage());
            return false;
        }
    }

    private void dispatchMediaKey(int keyCode) {
        try {
            AudioManager am = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
            if (am == null) return;
            long now = SystemClock.uptimeMillis();
            am.dispatchMediaKeyEvent(new KeyEvent(now, now,
                    KeyEvent.ACTION_DOWN, keyCode, 0));
            am.dispatchMediaKeyEvent(new KeyEvent(now, now,
                    KeyEvent.ACTION_UP, keyCode, 0));
        } catch (Throwable t) {
            Log.i(TAG, "media key: " + t.getMessage());
        }
    }

    // ------------------------------------------------------------- texto

    private static String pickName(String... values) {
        if (values == null) return "";
        String candidate = "";
        for (String v : values) {
            String clean = RadioMeta.cleanName(v);
            if (clean.length() == 0) continue;
            if (candidate.length() == 0) candidate = clean;
            // Preferir un nombre con letras sobre una cadena de solo dígitos.
            if (hasLetter(clean) && !hasLetter(candidate)) candidate = clean;
        }
        return candidate;
    }

    private static String pickDetail(String name, String... values) {
        if (values == null) return "";
        List<String> parts = new ArrayList<>();
        for (String v : values) {
            String s = v == null ? "" : v.trim();
            if (s.length() == 0) continue;
            if (s.equals(name)) continue;
            String clean = RadioMeta.cleanName(s);
            if (clean.length() == 0) continue;
            if (clean.equals(name)) continue;
            if (!parts.contains(clean)) parts.add(clean);
        }
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append(p);
            if (sb.length() > 90) break;
        }
        return sb.toString();
    }

    private static boolean hasLetter(String s) {
        if (s == null) return false;
        for (int i = 0; i < s.length(); i++) {
            if (Character.isLetter(s.charAt(i))) return true;
        }
        return false;
    }

    private static boolean looksOnline(String pkg, String[] texts) {
        StringBuilder sb = new StringBuilder(pkg == null ? "" : pkg);
        if (texts != null) {
            for (String t : texts) {
                if (t != null) sb.append(' ').append(t);
            }
        }
        return looksOnline(sb.toString());
    }

    private static boolean looksOnline(String... values) {
        if (values == null) return false;
        StringBuilder sb = new StringBuilder();
        for (String v : values) {
            if (v != null) sb.append(v).append(' ');
        }
        String s = sb.toString().toLowerCase(Locale.ROOT);
        return s.contains("online") || s.contains("en línea") || s.contains("stream")
                || s.contains("tunein") || s.contains("iheart") || s.contains("audacy")
                || s.contains("radio.net") || s.contains("myradio");
    }

    private static String text(String s) {
        return s == null ? "" : s.trim();
    }
}
