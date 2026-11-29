package com.hernandez.carlauncher;

import android.content.Context;
import android.content.SharedPreferences;

/** Preferencias únicas de la app. */
public final class Prefs {
    private static final String FILE = "hernandez_launcher";

    public static final int RADIO_MODE_AUTO = 0;
    public static final int RADIO_MODE_MEDIA = 1;
    public static final int RADIO_MODE_NOTIFICATION = 2;

    public static final int OBD_MODE_AUTO = 0;
    public static final int OBD_MODE_CLASSIC = 1;
    public static final int OBD_MODE_BLE = 2;

    private Prefs() {
    }

    private static SharedPreferences sp(Context c) {
        return c.getApplicationContext().getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    public static String radioPkg(Context c) {
        return sp(c).getString("radio_pkg", "");
    }

    public static String radioActivity(Context c) {
        return sp(c).getString("radio_activity", "");
    }

    public static void setRadio(Context c, String pkg, String activity) {
        sp(c).edit().putString("radio_pkg", pkg == null ? "" : pkg)
                .putString("radio_activity", activity == null ? "" : activity).apply();
    }

    public static int radioMode(Context c) {
        return sp(c).getInt("radio_mode", RADIO_MODE_AUTO);
    }

    public static void setRadioMode(Context c, int mode) {
        sp(c).edit().putInt("radio_mode", mode).apply();
    }

    public static String obdAddress(Context c) {
        return sp(c).getString("obd_address", "");
    }

    public static String obdName(Context c) {
        return sp(c).getString("obd_name", "");
    }

    public static void setObdDevice(Context c, String address, String name) {
        sp(c).edit().putString("obd_address", address == null ? "" : address)
                .putString("obd_name", name == null ? "" : name).apply();
    }

    public static int obdMode(Context c) {
        return sp(c).getInt("obd_mode", OBD_MODE_AUTO);
    }

    public static void setObdMode(Context c, int mode) {
        sp(c).edit().putInt("obd_mode", mode).apply();
    }

    public static boolean obdAuto(Context c) {
        return sp(c).getBoolean("obd_auto", true);
    }

    public static void setObdAuto(Context c, boolean auto) {
        sp(c).edit().putBoolean("obd_auto", auto).apply();
    }

    public static int wazeBackgroundDelay(Context c) {
        return sp(c).getInt("waze_bg_delay", 2500);
    }

    public static void setWazeBackgroundDelay(Context c, int ms) {
        sp(c).edit().putInt("waze_bg_delay", ms).apply();
    }

    public static boolean setupSeen(Context c) {
        return sp(c).getBoolean("setup_seen", false);
    }

    public static void setSetupSeen(Context c) {
        sp(c).edit().putBoolean("setup_seen", true).apply();
    }
}
