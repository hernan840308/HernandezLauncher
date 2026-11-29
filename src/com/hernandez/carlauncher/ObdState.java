package com.hernandez.carlauncher;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Instantánea del estado OBD que consume la interfaz. */
public final class ObdState {

    public boolean connected;
    public boolean connecting;
    public String status = "Desconectado";
    public String deviceName = "";
    public String protocol = "";
    public String error = "";
    public double speed = -1;
    public double rpm = -1;
    public double coolant = -1;
    public double voltage = -1;
    public double throttle = -1;
    public double intake = -1;
    public double fuel = -1;
    public double maf = -1;
    public double oil = -1;
    public long updatedAt;
    public int dtcCount = -1;
    public List<String> dtcs = new ArrayList<>();

    public ObdState copy() {
        ObdState s = new ObdState();
        s.connected = connected;
        s.connecting = connecting;
        s.status = status;
        s.deviceName = deviceName;
        s.protocol = protocol;
        s.error = error;
        s.speed = speed;
        s.rpm = rpm;
        s.coolant = coolant;
        s.voltage = voltage;
        s.throttle = throttle;
        s.intake = intake;
        s.fuel = fuel;
        s.maf = maf;
        s.oil = oil;
        s.updatedAt = updatedAt;
        s.dtcCount = dtcCount;
        s.dtcs = new ArrayList<>(dtcs);
        return s;
    }

    public String speedText() {
        if (speed < 0) return "—";
        return String.format(Locale.US, "%.0f", speed);
    }

    public String rpmText() {
        if (rpm < 0) return "—";
        return String.format(Locale.US, "%.0f", rpm);
    }

    public String coolantText() {
        if (coolant < -50) return "—";
        return String.format(Locale.US, "%.0f°", coolant);
    }

    public String voltageText() {
        if (voltage < 0) return "—";
        return String.format(Locale.US, "%.1f V", voltage);
    }

    public String throttleText() {
        if (throttle < 0) return "—";
        return String.format(Locale.US, "%.0f%%", throttle);
    }

    public String intakeText() {
        if (intake < -50) return "—";
        return String.format(Locale.US, "%.0f°", intake);
    }
}
