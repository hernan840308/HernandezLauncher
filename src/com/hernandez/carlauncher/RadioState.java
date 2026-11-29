package com.hernandez.carlauncher;

import java.util.Locale;

/** Estado visible de la tarjeta de radio. */
public final class RadioState {

    public String station = "";
    public String detail = "";
    public String band = "";
    public String pkg = "";
    public String source = "";
    public double frequency = -1;
    public boolean playing;
    public boolean available;
    public boolean pending;
    public boolean online;
    public long updatedAt;
    public long pendingUntil;

    public RadioState copy() {
        RadioState s = new RadioState();
        s.station = station;
        s.detail = detail;
        s.band = band;
        s.pkg = pkg;
        s.source = source;
        s.frequency = frequency;
        s.playing = playing;
        s.available = available;
        s.pending = pending;
        s.online = online;
        s.updatedAt = updatedAt;
        s.pendingUntil = pendingUntil;
        return s;
    }

    public boolean hasFrequency() {
        return frequency > 0;
    }

    public String frequencyLabel() {
        if (frequency > 0) return RadioMeta.format(frequency);
        return "—";
    }

    public String stationLabel() {
        if (station != null && station.length() > 0) return station;
        if (frequency > 0) return RadioMeta.format(frequency) + " " + band;
        return "Radio nativa";
    }

    public String badge() {
        if (pending) return "SINTONIZANDO";
        if (online) return playing ? "EN LÍNEA" : "EN PAUSA";
        return playing ? "EN VIVO" : "EN PAUSA";
    }

    public String sourceLabel() {
        if (online) return "ONLINE";
        if (band != null && band.length() > 0) return band;
        if (frequency > 0) return RadioMeta.band(frequency);
        return "RADIO";
    }

    public String detailLabel() {
        if (pending && (detail == null || detail.length() == 0)) {
            return "Cambiando de emisora…";
        }
        if (detail != null && detail.length() > 0) return detail;
        return "Radio nativa";
    }

    public String debug() {
        return String.format(Locale.US, "%s %.1f %s", band, frequency, station);
    }
}
