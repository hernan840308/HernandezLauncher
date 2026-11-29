package com.hernandez.carlauncher;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;
import android.util.Log;

/**
 * Mantiene la conexión OBD viva mientras el launcher está en segundo plano
 * (por ejemplo, con Waze navegando delante).
 */
public class ObdService extends Service {

    private static final String TAG = "HernandezObdSvc";
    private static final int NOTIFICATION_ID = 4102;

    public static final String ACTION_CONNECT = "com.hernandez.carlauncher.OBD_CONNECT";
    public static final String ACTION_DISCONNECT = "com.hernandez.carlauncher.OBD_DISCONNECT";
    public static final String ACTION_RECONNECT = "com.hernandez.carlauncher.OBD_RECONNECT";
    public static final String ACTION_DTC_READ = "com.hernandez.carlauncher.OBD_DTC_READ";
    public static final String ACTION_DTC_CLEAR = "com.hernandez.carlauncher.OBD_DTC_CLEAR";
    public static final String EXTRA_ADDRESS = "address";
    public static final String EXTRA_NAME = "name";
    public static final String EXTRA_MODE = "mode";

    private ObdManager manager;
    private NotificationManager notificationManager;
    private String lastNotificationText = "";
    private boolean foreground;

    @Override
    public void onCreate() {
        super.onCreate();
        notificationManager = (NotificationManager)
                getSystemService(Context.NOTIFICATION_SERVICE);
        manager = new ObdManager(this, new ObdManager.Callback() {
            @Override public void onState(ObdState state) {
                ObdBus.publish(state);
                updateNotification(state);
            }
        });
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? null : intent.getAction();
        if (intent == null) {
            // Reinicio del sistema: solo reconectar si el usuario lo dejó activo.
            if (Prefs.obdAuto(this) && Prefs.obdAddress(this).length() > 0) {
                startForegroundCompat("Reconectando OBD…");
                manager.connect(Prefs.obdAddress(this), Prefs.obdName(this),
                        Prefs.obdMode(this));
            } else {
                stopSelf();
            }
            return START_STICKY;
        }

        if (ACTION_DISCONNECT.equals(action)) {
            manager.disconnect();
            ObdState state = ObdBus.get();
            state.connected = false;
            state.connecting = false;
            state.status = "Desconectado";
            ObdBus.publish(state);
            stopForegroundCompat();
            stopSelf();
            return START_NOT_STICKY;
        }

        if (ACTION_DTC_READ.equals(action)) {
            if (!foreground) startForegroundCompat("OBD-II");
            manager.readDtcs();
            return START_STICKY;
        }
        if (ACTION_DTC_CLEAR.equals(action)) {
            if (!foreground) startForegroundCompat("OBD-II");
            manager.clearDtcs();
            return START_STICKY;
        }

        if (ACTION_RECONNECT.equals(action)) {
            String address = Prefs.obdAddress(this);
            if (address.length() > 0) {
                startForegroundCompat("Reconectando OBD…");
                manager.connect(address, Prefs.obdName(this), Prefs.obdMode(this));
            }
            return START_STICKY;
        }

        if (ACTION_CONNECT.equals(action)) {
            String address = intent.getStringExtra(EXTRA_ADDRESS);
            String name = intent.getStringExtra(EXTRA_NAME);
            int mode = intent.getIntExtra(EXTRA_MODE, Prefs.OBD_MODE_AUTO);
            if (address == null || address.length() == 0) return START_NOT_STICKY;
            Prefs.setObdDevice(this, address, name);
            Prefs.setObdMode(this, mode);
            startForegroundCompat("Conectando OBD…");
            manager.connect(address, name, mode);
            return START_STICKY;
        }

        // Acción desconocida: si ya estamos conectados, mantener el servicio.
        if (!foreground) startForegroundCompat("OBD-II");
        return START_STICKY;
    }

    private void startForegroundCompat(String text) {
        Notification n = buildNotification(text);
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(NOTIFICATION_ID, n,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE);
            } else {
                startForeground(NOTIFICATION_ID, n);
            }
            foreground = true;
            lastNotificationText = text;
        } catch (Throwable t) {
            Log.w(TAG, "No se pudo iniciar foreground: " + t.getMessage());
        }
    }

    private void stopForegroundCompat() {
        try {
            if (Build.VERSION.SDK_INT >= 24) {
                stopForeground(STOP_FOREGROUND_REMOVE);
            } else {
                stopForeground(true);
            }
        } catch (Throwable ignored) {
        }
        foreground = false;
    }

    private void updateNotification(ObdState s) {
        if (!foreground) return;
        String text;
        if (s.connected) {
            text = (s.deviceName.length() > 0 ? s.deviceName : "VLinker")
                    + (s.protocol.length() > 0 ? " · " + s.protocol : "")
                    + " · conectado";
        } else if (s.connecting) {
            text = "Conectando con el adaptador…";
        } else if (s.error != null && s.error.length() > 0) {
            text = "Reconectando · " + s.error;
        } else {
            text = s.status == null ? "Desconectado" : s.status;
        }
        if (text.equals(lastNotificationText)) return;
        lastNotificationText = text;
        try {
            if (notificationManager != null) {
                notificationManager.notify(NOTIFICATION_ID, buildNotification(text));
            }
        } catch (Throwable ignored) {
        }
    }

    private Notification buildNotification(String text) {
        Intent open = new Intent(this, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent content = PendingIntent.getActivity(this, 0, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Intent disconnect = new Intent(this, ObdService.class)
                .setAction(ACTION_DISCONNECT);
        PendingIntent disconnectPi = PendingIntent.getService(this, 1, disconnect,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) {
            b = new Notification.Builder(this, CarLauncherApp.OBD_CHANNEL);
        } else {
            b = new Notification.Builder(this);
        }
        return b.setSmallIcon(R.drawable.ic_car)
                .setContentTitle("Hernandez Launcher · OBD-II")
                .setContentText(text)
                .setContentIntent(content)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setCategory(Notification.CATEGORY_SERVICE)
                .addAction(new Notification.Action.Builder(
                        android.R.drawable.ic_menu_close_clear_cancel,
                        "Desconectar", disconnectPi).build())
                .build();
    }

    @Override
    public void onDestroy() {
        if (manager != null) manager.shutdown();
        super.onDestroy();
        foreground = false;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
