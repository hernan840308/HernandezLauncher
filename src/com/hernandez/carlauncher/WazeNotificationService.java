package com.hernandez.carlauncher;

import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.util.Log;

/**
 * Escucha las notificaciones de Waze (próxima maniobra, distancia y ETA) y de la
 * radio nativa (emisora y botones anterior/siguiente).
 */
public class WazeNotificationService extends NotificationListenerService {

    private static final String TAG = "HernandezNotify";

    @Override
    public void onListenerConnected() {
        super.onListenerConnected();
        NotificationStore.setConnected(true);
        refreshActive();
        Log.i(TAG, "listener conectado");
    }

    @Override
    public void onListenerDisconnected() {
        super.onListenerDisconnected();
        NotificationStore.setConnected(false);
        Log.i(TAG, "listener desconectado");
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        process(sbn);
    }

    @Override
    public void onNotificationRemoved(StatusBarNotification sbn) {
        if (sbn == null) return;
        String pkg = sbn.getPackageName();
        if (isWaze(pkg)) {
            NotificationStore.clearWaze(sbn.getId());
        } else if (isRadio(pkg)) {
            NotificationStore.Snapshot current = NotificationStore.getRadio();
            if (current != null && current.id == sbn.getId() && current.pkg.equals(pkg)) {
                NotificationStore.clearRadio(pkg);
            }
        }
    }

    private void refreshActive() {
        StatusBarNotification[] active;
        try {
            active = getActiveNotifications();
        } catch (Throwable t) {
            return;
        }
        if (active == null) return;
        boolean wazeSeen = false;
        boolean radioSeen = false;
        for (StatusBarNotification sbn : active) {
            if (sbn == null) continue;
            String pkg = sbn.getPackageName();
            if (isWaze(pkg)) wazeSeen = true;
            if (isRadio(pkg)) radioSeen = true;
            process(sbn);
        }
        if (!wazeSeen) NotificationStore.clearWazeAll();
        if (!radioSeen) NotificationStore.clearRadio(null);
    }

    private void process(StatusBarNotification sbn) {
        if (sbn == null) return;
        String pkg = sbn.getPackageName();
        if (isWaze(pkg)) {
            NotificationStore.Snapshot s = NotificationStore.fromStatusBar(sbn);
            if (s == null) return;
            if (!looksLikeNavigation(s)) return;
            NotificationStore.putWaze(s);
        } else if (isRadio(pkg)) {
            NotificationStore.Snapshot s = NotificationStore.fromStatusBar(sbn);
            if (s == null) return;
            // Sin texto ni botones no aporta nada a la tarjeta.
            if (s.actions.isEmpty() && s.anyText().length() == 0) return;
            NotificationStore.putRadio(s);
        }
    }

    private boolean looksLikeNavigation(NotificationStore.Snapshot s) {
        if (s == null) return false;
        String text = s.anyText();
        if (text.length() == 0) return false;
        if ("navigation".equalsIgnoreCase(s.category)) return true;
        if (s.ongoing) return true;
        String lower = text.toLowerCase(java.util.Locale.ROOT);
        return lower.contains(" km") || lower.contains(" m ") || lower.contains("min")
                || lower.contains("ruta") || lower.contains("llegada")
                || lower.contains("turn") || lower.contains("gira");
    }

    private boolean isWaze(String pkg) {
        return pkg != null && (pkg.equals("com.waze") || pkg.startsWith("com.waze."));
    }

    private boolean isRadio(String pkg) {
        if (pkg == null || pkg.length() == 0) return false;
        if (pkg.equals(getPackageName())) return false;
        String configured = Prefs.radioPkg(this);
        if (configured != null && configured.length() > 0) {
            return pkg.equals(configured);
        }
        return RadioMeta.looksLikeRadio(pkg, null);
    }
}
