package com.hernandez.carlauncher;

import android.os.Handler;
import android.os.Looper;

import java.util.concurrent.CopyOnWriteArrayList;

/** Bus en proceso para el estado OBD (servicio -> actividad). */
public final class ObdBus {

    public interface Listener {
        void onObdState(ObdState state);
    }

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final CopyOnWriteArrayList<Listener> LISTENERS =
            new CopyOnWriteArrayList<>();
    private static volatile ObdState state = new ObdState();

    private ObdBus() {
    }

    public static ObdState get() {
        return state.copy();
    }

    public static void publish(ObdState next) {
        if (next == null) return;
        state = next.copy();
        MAIN.post(new Runnable() {
            @Override public void run() {
                ObdState snapshot = state;
                for (Listener l : LISTENERS) {
                    try {
                        l.onObdState(snapshot);
                    } catch (Throwable ignored) {
                    }
                }
            }
        });
    }

    public static void addListener(Listener l) {
        if (l != null && !LISTENERS.contains(l)) LISTENERS.add(l);
    }

    public static void removeListener(Listener l) {
        LISTENERS.remove(l);
    }
}
