package com.hernandez.carlauncher;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.Context;
import android.service.notification.StatusBarNotification;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Guarda la última notificación útil de Waze y de la radio nativa. El servicio
 * de notificaciones escribe aquí y la actividad se suscribe para actualizar la UI.
 */
public final class NotificationStore {

    public interface Listener {
        void onNotificationStoreChanged();
    }

    public static final class Action {
        public final String label;
        public final PendingIntent intent;

        Action(String label, PendingIntent intent) {
            this.label = label;
            this.intent = intent;
        }
    }

    public static final class Snapshot {
        public String pkg = "";
        public int id;
        public String tag = "";
        public String title = "";
        public String text = "";
        public String bigText = "";
        public String subText = "";
        public String category = "";
        public boolean ongoing;
        public boolean clearable = true;
        public long when;
        public long capturedAt;
        public List<Action> actions = new ArrayList<>();

        public String signature() {
            return pkg + "|" + id + "|" + title + "|" + text + "|" + bigText
                    + "|" + subText + "|" + ongoing + "|" + actions.size();
        }

        public String anyText() {
            StringBuilder sb = new StringBuilder();
            append(sb, title);
            append(sb, text);
            append(sb, bigText);
            append(sb, subText);
            return sb.toString();
        }

        private static void append(StringBuilder sb, String s) {
            if (s == null || s.length() == 0) return;
            if (sb.length() > 0) sb.append(" · ");
            sb.append(s);
        }
    }

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final CopyOnWriteArrayList<Listener> LISTENERS =
            new CopyOnWriteArrayList<>();
    private static volatile Snapshot radio;
    private static volatile Snapshot waze;
    private static volatile boolean connected;

    private NotificationStore() {
    }

    public static void addListener(Listener l) {
        if (l != null && !LISTENERS.contains(l)) LISTENERS.add(l);
    }

    public static void removeListener(Listener l) {
        LISTENERS.remove(l);
    }

    public static Snapshot getRadio() {
        Snapshot s = radio;
        return s;
    }

    public static Snapshot getWaze() {
        return waze;
    }

    public static boolean hasRadio() {
        return radio != null;
    }

    public static boolean hasWaze() {
        return waze != null;
    }

    public static void setConnected(boolean value) {
        connected = value;
    }

    public static boolean isConnected() {
        return connected;
    }

    public static void putRadio(Snapshot snapshot) {
        if (snapshot == null) return;
        Snapshot old = radio;
        if (old != null && old.signature().equals(snapshot.signature())) {
            old.capturedAt = Math.max(old.capturedAt, snapshot.capturedAt);
            return;
        }
        radio = snapshot;
        notifyChanged();
    }

    public static void clearRadio(String pkg) {
        Snapshot old = radio;
        if (old == null) return;
        if (pkg == null || pkg.equals(old.pkg)) {
            radio = null;
            notifyChanged();
        }
    }

    public static void putWaze(Snapshot snapshot) {
        if (snapshot == null) return;
        Snapshot old = waze;
        if (old != null && old.signature().equals(snapshot.signature())) {
            old.capturedAt = Math.max(old.capturedAt, snapshot.capturedAt);
            return;
        }
        waze = snapshot;
        notifyChanged();
    }

    public static void clearWaze(int id) {
        Snapshot old = waze;
        if (old == null) return;
        if (old.id == id) {
            waze = null;
            notifyChanged();
        }
    }

    public static void clearWazeAll() {
        if (waze != null) {
            waze = null;
            notifyChanged();
        }
    }

    public static void notifyChanged() {
        MAIN.post(new Runnable() {
            @Override public void run() {
                for (Listener l : LISTENERS) {
                    try {
                        l.onNotificationStoreChanged();
                    } catch (Throwable ignored) {
                    }
                }
            }
        });
    }

    public static Snapshot fromStatusBar(StatusBarNotification sbn) {
        if (sbn == null) return null;
        Notification n = sbn.getNotification();
        if (n == null) return null;
        Snapshot s = new Snapshot();
        s.pkg = sbn.getPackageName() == null ? "" : sbn.getPackageName();
        s.id = sbn.getId();
        s.tag = sbn.getTag() == null ? "" : sbn.getTag();
        Bundle e = n.extras;
        if (e != null) {
            s.title = str(e.getCharSequence(Notification.EXTRA_TITLE));
            s.text = str(e.getCharSequence(Notification.EXTRA_TEXT));
            CharSequence big = e.getCharSequence(Notification.EXTRA_BIG_TEXT);
            s.bigText = str(big);
            s.subText = str(e.getCharSequence(Notification.EXTRA_SUB_TEXT));
            if (s.title.length() == 0) {
                s.title = str(e.getCharSequence(Notification.EXTRA_TITLE_BIG));
            }
        }
        s.category = n.category == null ? "" : n.category;
        s.ongoing = (n.flags & Notification.FLAG_ONGOING_EVENT) != 0;
        s.clearable = (n.flags & Notification.FLAG_ONGOING_EVENT) == 0;
        s.when = n.when;
        s.capturedAt = System.currentTimeMillis();
        if (n.actions != null) {
            for (Notification.Action a : n.actions) {
                if (a == null) continue;
                s.actions.add(new Action(str(a.title), a.actionIntent));
            }
        }
        return s;
    }

    private static String str(CharSequence cs) {
        if (cs == null) return "";
        return cs.toString().replace('\n', ' ').trim();
    }

    public static boolean isListenerEnabled(Context context) {
        try {
            NotificationManager nm = (NotificationManager)
                    context.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return false;
            ComponentName cn = new ComponentName(context, WazeNotificationService.class);
            if (android.os.Build.VERSION.SDK_INT >= 27) {
                return nm.isNotificationListenerAccessGranted(cn);
            }
            String flat = android.provider.Settings.Secure.getString(
                    context.getContentResolver(), "enabled_notification_listeners");
            return flat != null && flat.contains(context.getPackageName());
        } catch (Throwable t) {
            return false;
        }
    }

    /** Elige la acción de la notificación que representa "siguiente"/"anterior". */
    public static PendingIntent findAction(Snapshot snapshot, int direction) {
        if (snapshot == null || snapshot.actions.isEmpty()) return null;
        int found = -1;
        for (int i = 0; i < snapshot.actions.size(); i++) {
            Action a = snapshot.actions.get(i);
            String label = a.label == null ? "" : a.label.toLowerCase(Locale.ROOT);
            if (direction > 0) {
                if (label.contains("next") || label.contains("siguiente")
                        || label.contains("adelante") || label.contains("avanz")) {
                    found = i;
                    break;
                }
            } else {
                if (label.contains("prev") || label.contains("anterior")
                        || label.contains("atrás") || label.contains("atras")
                        || label.contains("retroced")) {
                    found = i;
                    break;
                }
            }
        }
        if (found < 0) {
            // La notificación típica de la radio MTK es [anterior, play/stop, siguiente].
            if (snapshot.actions.size() >= 3) {
                found = direction > 0 ? snapshot.actions.size() - 1 : 0;
            } else if (snapshot.actions.size() == 2) {
                found = direction > 0 ? 1 : 0;
            }
        }
        if (found < 0 || found >= snapshot.actions.size()) return null;
        return snapshot.actions.get(found).intent;
    }

    public static PendingIntent findPlayPauseAction(Snapshot snapshot) {
        if (snapshot == null) return null;
        for (Action a : snapshot.actions) {
            String label = a.label == null ? "" : a.label.toLowerCase(Locale.ROOT);
            if (label.contains("play") || label.contains("pause")
                    || label.contains("reproduc") || label.contains("pausa")
                    || label.contains("detener") || label.contains("stop")) {
                return a.intent;
            }
        }
        if (snapshot.actions.size() == 3) return snapshot.actions.get(1).intent;
        return null;
    }
}
