package com.hernandez.carlauncher;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.os.Binder;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Parcel;
import android.os.RemoteException;
import android.util.Log;
import android.view.KeyEvent;

import java.util.Locale;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Backend para la radio Hengchen/HCN que traen las pantallas Essgoo/Hiword
 * (Android 15, CAN Hiword). Se enlaza al servicio propio del fabricante:
 *
 *   package  com.hcn.autoradio
 *   service  com.hcn.autoradio.service.FMPlugService
 *   action   com.hcn.autoradio.FM_PLUG_SERVICE
 *   AIDL     com.hcn.autoradio.IRadioServiceAPI / IRadioCallBack
 *
 * Hay dos contratos conocidos (31 y 25 transacciones). Se detectan igual que en
 * LiteDash: la lectura de frecuencia de la transacción 19 (contrato nuevo) o 18
 * (antiguo) devuelve un valor válido. El callback entrega eventos 100
 * (frecuencia), 101 (fin de búsqueda) y 103 (nombre RDS).
 *
 * Los botones siguiente/anterior se envían como MEDIA_BUTTON al paquete HCN,
 * que es el mecanismo que usa la app de radio del fabricante.
 */
final class HcnRadio {

    private static final String TAG = "HernandezHcn";
    static final String PACKAGE = "com.hcn.autoradio";
    private static final String PACKAGE_ALT = "com.hcn.radio";
    private static final String SERVICE_CLASS = "com.hcn.autoradio.service.FMPlugService";
    private static final String SERVICE_CLASS_ALT = "com.hcn.radio.service.FMPlugService";
    private static final String ACTION = "com.hcn.autoradio.FM_PLUG_SERVICE";
    private static final String ACTION_ALT = "com.hcn.radio.FM_PLUG_SERVICE";
    private static final String DESCRIPTOR = "com.hcn.autoradio.IRadioServiceAPI";
    private static final String CALLBACK_DESCRIPTOR = "com.hcn.autoradio.IRadioCallBack";

    private static final int T_REGISTER_CALLBACK = 3;
    private static final int T_UNREGISTER_CALLBACK = 4;
    private static final int T_FREQ_31 = 19;
    private static final int T_RDS_31 = 20;
    private static final int T_PLAY_31 = 29;
    private static final int T_FOCUS_31 = 30;
    private static final int T_STOP_31 = 31;
    private static final int T_FREQ_25 = 18;
    private static final int T_PLAY_25 = 25;

    static final class State {
        boolean connected;
        boolean playing;
        boolean seeking;
        double frequency = -1;
        boolean fm = true;
        String station = "";
        int raw;
        long updatedAt;

        State copy() {
            State s = new State();
            s.connected = connected;
            s.playing = playing;
            s.seeking = seeking;
            s.frequency = frequency;
            s.fm = fm;
            s.station = station;
            s.raw = raw;
            s.updatedAt = updatedAt;
            return s;
        }

        String signature() {
            return connected + "|" + playing + "|" + seeking + "|"
                    + Math.round(frequency * 10.0) + "|" + fm + "|" + station;
        }
    }

    interface Listener {
        void onHcnState(State state);
        void onHcnConnection(boolean connected);
    }

    private final Context context;
    private final Listener listener;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final State state = new State();
    private final Object stateLock = new Object();

    private ScheduledExecutorService poller;
    private ScheduledExecutorService io;
    private volatile IBinder binder;
    private volatile int contract = 31;
    private volatile boolean started;
    private volatile boolean bound;
    private volatile boolean connected;
    private volatile boolean callbackRegistered;
    private volatile boolean pausedByUser;
    private volatile String boundPackage = PACKAGE;
    private String lastSignature = "";
    private long lastCommandAt;
    private long lastFrequencyChangeAt;
    private int bindAttempts;

    private final Runnable rebind = new Runnable() {
        @Override public void run() {
            if (started && !bound) bind();
        }
    };

    private final Runnable bindTimeout = new Runnable() {
        @Override public void run() {
            if (started && !connected) {
                Log.i(TAG, "timeout esperando FMPlugService; reintento");
                unbindInternal();
                scheduleRebind();
            }
        }
    };

    private final IBinder.DeathRecipient deathRecipient = new IBinder.DeathRecipient() {
        @Override public void binderDied() {
            main.post(new Runnable() {
                @Override public void run() {
                    Log.i(TAG, "FMPlugService murió");
                    handleDisconnected();
                }
            });
        }
    };

    private final ServiceConnection connection = new ServiceConnection() {
        @Override public void onServiceConnected(ComponentName name, IBinder service) {
            main.removeCallbacks(bindTimeout);
            if (!started || service == null) return;
            String descriptor = null;
            try {
                descriptor = service.getInterfaceDescriptor();
            } catch (Throwable ignored) {
            }
            if (descriptor != null && !DESCRIPTOR.equals(descriptor)) {
                Log.i(TAG, "FMPlugService con interfaz inesperada: " + descriptor);
                handleDisconnected();
                return;
            }
            binder = service;
            try {
                service.linkToDeath(deathRecipient, 0);
            } catch (Throwable ignored) {
            }
            try {
                io().execute(new Runnable() {
                    @Override public void run() {
                        setup();
                    }
                });
            } catch (Throwable t) {
                Log.i(TAG, "no se pudo iniciar setup: " + t.getMessage());
            }
        }

        @Override public void onServiceDisconnected(ComponentName name) {
            Log.i(TAG, "FMPlugService desconectado");
            handleDisconnected();
        }

        @Override public void onBindingDied(ComponentName name) {
            Log.i(TAG, "FMPlugService binding died");
            handleDisconnected();
        }

        @Override public void onNullBinding(ComponentName name) {
            Log.i(TAG, "FMPlugService sin interfaz");
            handleDisconnected();
        }
    };

    private final Binder callback = new Binder() {
        {
            attachInterface(null, CALLBACK_DESCRIPTOR);
        }

        @Override
        protected boolean onTransact(int code, Parcel data, Parcel reply, int flags)
                throws RemoteException {
            if (code == 1) {
                data.enforceInterface(CALLBACK_DESCRIPTOR);
                final int event = data.readInt();
                final String value = data.readString();
                if (reply != null) reply.writeNoException();
                main.post(new Runnable() {
                    @Override public void run() {
                        handleEvent(event, value);
                    }
                });
                return true;
            }
            return super.onTransact(code, data, reply, flags);
        }
    };

    HcnRadio(Context context, Listener listener) {
        this.context = context.getApplicationContext();
        this.listener = listener;
    }

    static boolean isAvailable(Context context) {
        return installedPackage(context) != null;
    }

    static String installedPackage(Context context) {
        PackageManager pm = context.getPackageManager();
        try {
            pm.getPackageInfo(PACKAGE, 0);
            return PACKAGE;
        } catch (Throwable ignored) {
        }
        try {
            pm.getPackageInfo(PACKAGE_ALT, 0);
            return PACKAGE_ALT;
        } catch (Throwable ignored) {
        }
        return null;
    }

    static boolean validRawFrequency(int raw) {
        return RadioMeta.isHcnRawValid(raw);
    }

    static double frequencyFromRaw(int raw) {
        return RadioMeta.hcnFrequency(raw);
    }

    private static boolean rawIsFm(int raw) {
        return raw >= 6400 && raw <= 108100;
    }

    void start() {
        if (started) return;
        started = true;
        bindAttempts = 0;
        io();
        bind();
    }

    void stop() {
        started = false;
        connected = false;
        main.removeCallbacks(rebind);
        main.removeCallbacks(bindTimeout);
        stopPolling();
        IBinder b = binder;
        binder = null;
        if (b != null && callbackRegistered) {
            unregisterCallback(b);
        }
        if (b != null) {
            try {
                b.unlinkToDeath(deathRecipient, 0);
            } catch (Throwable ignored) {
            }
        }
        unbindInternal();
        if (io != null) {
            io.shutdownNow();
            io = null;
        }
        synchronized (stateLock) {
            state.connected = false;
        }
        notifyConnection(false);
    }

    boolean isConnected() {
        return connected && binder != null;
    }

    String describe() {
        if (!started) return "Detenida";
        if (connected && binder != null) {
            return "Conectada · contrato " + contract;
        }
        return bound ? "Conectando…" : "Buscando servicio…";
    }

    State getState() {
        synchronized (stateLock) {
            return state.copy();
        }
    }

    void refresh() {
        if (binder == null) return;
        io().execute(new Runnable() {
            @Override public void run() {
                pollOnce(true);
            }
        });
    }

    void next() {
        command(true);
    }

    void previous() {
        command(false);
    }

    void togglePlay() {
        if (state.playing) pause();
        else play();
    }

    private void command(boolean next) {
        lastCommandAt = System.currentTimeMillis();
        pausedByUser = false;
        synchronized (stateLock) {
            state.playing = true;
            state.seeking = true;
            state.station = "";
            state.updatedAt = lastCommandAt;
        }
        emitState(true);
        sendMediaKey(next ? KeyEvent.KEYCODE_MEDIA_NEXT : KeyEvent.KEYCODE_MEDIA_PREVIOUS);
        fastPoll();
    }

    private void play() {
        boolean ok = false;
        IBinder b = binder;
        if (b != null) {
            if (contract == 31) {
                Boolean result = transactBool(b, T_PLAY_31);
                if (result != null && result) {
                    transactVoid(b, T_FOCUS_31);
                    ok = true;
                }
            } else {
                Boolean result = transactBool(b, T_PLAY_25);
                ok = result != null && result;
            }
        }
        if (!ok) sendMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY);
        lastCommandAt = System.currentTimeMillis();
        pausedByUser = false;
        synchronized (stateLock) {
            state.playing = true;
            state.connected = true;
            state.updatedAt = lastCommandAt;
        }
        emitState(true);
        fastPoll();
    }

    private void pause() {
        boolean ok = false;
        IBinder b = binder;
        if (b != null && contract == 31) {
            ok = transactVoid(b, T_STOP_31);
        }
        if (!ok) sendMediaKey(KeyEvent.KEYCODE_MEDIA_PAUSE);
        lastCommandAt = System.currentTimeMillis();
        pausedByUser = true;
        synchronized (stateLock) {
            state.playing = false;
            state.updatedAt = lastCommandAt;
        }
        emitState(true);
    }

    // ------------------------------------------------------------ binding

    private void bind() {
        if (!started || bound) return;
        String pkg = installedPackage(context);
        if (pkg == null) {
            notifyConnection(false);
            return;
        }
        boundPackage = pkg;
        boolean alt = PACKAGE_ALT.equals(pkg);
        Intent intent = new Intent(alt ? ACTION_ALT : ACTION)
                .setComponent(new ComponentName(pkg, alt ? SERVICE_CLASS_ALT : SERVICE_CLASS))
                .addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES);
        try {
            bound = context.bindService(intent, connection, Context.BIND_AUTO_CREATE);
        } catch (Throwable t) {
            Log.i(TAG, "bindService: " + t.getMessage());
            bound = false;
        }
        if (bound) {
            main.postDelayed(bindTimeout, 6000L);
        } else {
            scheduleRebind();
        }
    }

    private void scheduleRebind() {
        if (!started) return;
        bindAttempts++;
        main.removeCallbacks(rebind);
        main.postDelayed(rebind, Math.min(6000L, 1500L + bindAttempts * 500L));
    }

    private void unbindInternal() {
        if (bound) {
            try {
                context.unbindService(connection);
            } catch (Throwable ignored) {
            }
        }
        bound = false;
    }

    private void handleDisconnected() {
        if (Looper.myLooper() != main.getLooper()) {
            main.post(new Runnable() {
                @Override public void run() {
                    handleDisconnected();
                }
            });
            return;
        }
        main.removeCallbacks(bindTimeout);
        stopPolling();
        connected = false;
        callbackRegistered = false;
        binder = null;
        synchronized (stateLock) {
            state.connected = false;
            state.playing = false;
        }
        notifyConnection(false);
        unbindInternal();
        scheduleRebind();
    }

    private ScheduledExecutorService io() {
        if (io == null || io.isShutdown()) {
            io = Executors.newSingleThreadScheduledExecutor();
        }
        return io;
    }

    private void setup() {
        IBinder b = binder;
        if (b == null || !started) return;
        Integer freq31 = transactInt(b, T_FREQ_31);
        Integer freq25 = null;
        if (freq31 != null && validRawFrequency(freq31)) {
            contract = 31;
        } else {
            freq25 = transactInt(b, T_FREQ_25);
            if (freq25 != null && validRawFrequency(freq25)) {
                contract = 25;
            } else if (freq31 != null) {
                contract = 31;
            } else if (freq25 != null) {
                contract = 25;
            } else {
                contract = 31;
            }
        }
        registerCallback(b);
        connected = true;
        synchronized (stateLock) {
            state.connected = true;
            state.playing = false;
            state.seeking = false;
        }
        pollOnce(true);
        startPolling();
        notifyConnection(true);
        emitState(true);
    }

    private void registerCallback(IBinder b) {
        boolean ok = transactWithBinder(b, T_REGISTER_CALLBACK, callback);
        if (!ok) ok = transactWithBinder(b, T_UNREGISTER_CALLBACK, callback);
        callbackRegistered = ok;
        if (!ok) Log.i(TAG, "el servicio no aceptó el callback; se usará sondeo");
    }

    private void unregisterCallback(IBinder b) {
        try {
            transactWithBinder(b, T_UNREGISTER_CALLBACK, callback);
        } catch (Throwable ignored) {
        }
    }

    private void startPolling() {
        stopPolling();
        poller = Executors.newSingleThreadScheduledExecutor();
        poller.scheduleWithFixedDelay(new Runnable() {
            @Override public void run() {
                pollOnce(false);
            }
        }, 700L, 900L, TimeUnit.MILLISECONDS);
    }

    private void stopPolling() {
        if (poller != null) {
            poller.shutdownNow();
            poller = null;
        }
    }

    private void fastPoll() {
        long[] delays = {100L, 250L, 500L, 900L, 1500L};
        ScheduledExecutorService ex = io();
        for (long delay : delays) {
            try {
                ex.schedule(new Runnable() {
                    @Override public void run() {
                        pollOnce(false);
                    }
                }, delay, TimeUnit.MILLISECONDS);
            } catch (Throwable ignored) {
            }
        }
    }

    // ------------------------------------------------------------ estado

    private void pollOnce(boolean initial) {
        IBinder b = binder;
        if (b == null || !started) return;
        int code = contract == 31 ? T_FREQ_31 : T_FREQ_25;
        Integer rawValue = transactInt(b, code);
        if (rawValue == null) {
            Log.i(TAG, "lectura de frecuencia falló");
            handleDisconnected();
            return;
        }
        int raw = rawValue;
        long now = System.currentTimeMillis();
        boolean changed = false;
        synchronized (stateLock) {
            if (!state.connected) {
                state.connected = true;
                changed = true;
            }
            if (validRawFrequency(raw)) {
                double frequency = frequencyFromRaw(raw);
                if (frequency > 0 && Math.abs(frequency - state.frequency) > 0.001) {
                    state.frequency = frequency;
                    state.fm = rawIsFm(raw);
                    state.station = "";
                    state.raw = raw;
                    lastFrequencyChangeAt = now;
                    changed = true;
                }
                state.raw = raw;
                if (!pausedByUser && !state.playing && now - lastCommandAt > 900L) {
                    state.playing = true;
                    changed = true;
                }
                if (state.seeking && (changed || now - lastCommandAt > 2200L)) {
                    state.seeking = false;
                    changed = true;
                }
            } else {
                // Radio apagada o sin sintonía; conservamos la última emisora.
                // Dar margen tras pulsar play para que el sintonizador arranque.
                if (state.playing && now - lastCommandAt > 2500L) {
                    state.playing = false;
                    changed = true;
                }
            }
            state.updatedAt = now;
        }

        boolean seeking;
        synchronized (stateLock) {
            seeking = state.seeking;
        }
        if (contract == 31 && !seeking
                && (initial || now - lastFrequencyChangeAt > 650L)) {
            String ps = transactString(b, T_RDS_31);
            String clean = cleanStation(ps);
            if (clean.length() > 0) {
                synchronized (stateLock) {
                    if (!clean.equals(state.station)) {
                        state.station = clean;
                        changed = true;
                    }
                }
            }
        }
        if (changed) emitState(false);
    }

    private void handleEvent(int event, String value) {
        if (!started) return;
        long now = System.currentTimeMillis();
        boolean changed = false;
        if (event == 100) {
            int raw;
            try {
                raw = Integer.parseInt(value == null ? "" : value.trim());
            } catch (Throwable t) {
                return;
            }
            double frequency = frequencyFromRaw(raw);
            if (frequency > 0) {
                synchronized (stateLock) {
                    if (Math.abs(frequency - state.frequency) > 0.001) {
                        state.station = "";
                        lastFrequencyChangeAt = now;
                        changed = true;
                    }
                    state.frequency = frequency;
                    state.fm = rawIsFm(raw);
                    state.raw = raw;
                    state.seeking = false;
                    if (!pausedByUser) state.playing = true;
                    state.connected = true;
                    state.updatedAt = now;
                }
            }
        } else if (event == 101) {
            synchronized (stateLock) {
                state.seeking = false;
                if (!pausedByUser) state.playing = true;
                state.updatedAt = now;
            }
            changed = true;
        } else if (event == 103) {
            String clean = cleanStation(value);
            if (clean.length() > 0) {
                synchronized (stateLock) {
                    if (!state.seeking) {
                        state.station = clean;
                        state.updatedAt = now;
                        changed = true;
                    }
                }
            }
        }
        if (changed) emitState(false);
    }

    private void emitState(boolean force) {
        final State snapshot;
        synchronized (stateLock) {
            snapshot = state.copy();
        }
        String signature = snapshot.signature();
        if (!force && signature.equals(lastSignature)) return;
        lastSignature = signature;
        main.post(new Runnable() {
            @Override public void run() {
                if (listener != null) {
                    try {
                        listener.onHcnState(snapshot);
                    } catch (Throwable ignored) {
                    }
                }
            }
        });
    }

    private void notifyConnection(final boolean value) {
        main.post(new Runnable() {
            @Override public void run() {
                if (listener != null) {
                    try {
                        listener.onHcnConnection(value);
                    } catch (Throwable ignored) {
                    }
                }
            }
        });
    }

    // ------------------------------------------------------------ comandos

    private void sendMediaKey(int keyCode) {
        String pkg = boundPackage != null ? boundPackage : PACKAGE;
        for (int action : new int[]{KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP}) {
            try {
                Intent intent = new Intent(Intent.ACTION_MEDIA_BUTTON)
                        .setPackage(pkg)
                        .putExtra(Intent.EXTRA_KEY_EVENT, new KeyEvent(action, keyCode))
                        .addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES);
                context.sendBroadcast(intent);
            } catch (Throwable t) {
                Log.i(TAG, "media key HCN: " + t.getMessage());
            }
        }
    }

    // ------------------------------------------------------------ Binder

    private Integer transactInt(IBinder b, int code) {
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(DESCRIPTOR);
            if (!b.transact(code, data, reply, 0)) return null;
            reply.readException();
            return reply.readInt();
        } catch (Throwable t) {
            return null;
        } finally {
            reply.recycle();
            data.recycle();
        }
    }

    private String transactString(IBinder b, int code) {
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(DESCRIPTOR);
            if (!b.transact(code, data, reply, 0)) return null;
            reply.readException();
            return reply.readString();
        } catch (Throwable t) {
            return null;
        } finally {
            reply.recycle();
            data.recycle();
        }
    }

    private Boolean transactBool(IBinder b, int code) {
        Integer value = transactInt(b, code);
        return value == null ? null : value != 0;
    }

    private boolean transactVoid(IBinder b, int code) {
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(DESCRIPTOR);
            if (!b.transact(code, data, reply, 0)) return false;
            reply.readException();
            return true;
        } catch (Throwable t) {
            return false;
        } finally {
            reply.recycle();
            data.recycle();
        }
    }

    private boolean transactWithBinder(IBinder b, int code, IBinder argument) {
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(DESCRIPTOR);
            data.writeStrongBinder(argument);
            if (!b.transact(code, data, reply, 0)) return false;
            reply.readException();
            return true;
        } catch (Throwable t) {
            return false;
        } finally {
            reply.recycle();
            data.recycle();
        }
    }

    private static String cleanStation(String value) {
        if (value == null) return "";
        String s = value.replace('\u0000', ' ')
                .replaceAll("\\p{Cntrl}", " ")
                .replaceAll("\\s+", " ")
                .trim();
        String lower = s.toLowerCase(Locale.ROOT);
        if (lower.equals("unknown") || lower.equals("not provided")
                || lower.equals("null") || lower.length() < 2) {
            return "";
        }
        return s;
    }
}
