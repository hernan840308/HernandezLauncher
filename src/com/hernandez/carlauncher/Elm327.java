package com.hernandez.carlauncher;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Protocolo ELM327 (VLinker). Clase pura para poder probarla sin Android.
 *
 * Se inicializa con ATH0 (sin cabeceras) y ATS1 (con espacios), pero los
 * analizadores aceptan también respuestas sin espacios o con cabeceras.
 */
public final class Elm327 {

    public static final String CMD_RESET = "ATZ";
    public static final String CMD_ECHO_OFF = "ATE0";
    public static final String CMD_LINEFEED_OFF = "ATL0";
    public static final String CMD_SPACES_ON = "ATS1";
    public static final String CMD_HEADERS_OFF = "ATH0";
    public static final String CMD_AUTO_PROTOCOL = "ATSP0";
    public static final String CMD_PROTOCOL = "ATDPN";
    public static final String CMD_SUPPORTED = "0100";

    public static final int PID_RPM = 0x0C;
    public static final int PID_SPEED = 0x0D;
    public static final int PID_COOLANT = 0x05;
    public static final int PID_VOLTAGE = 0x42;
    public static final int PID_THROTTLE = 0x11;
    public static final int PID_INTAKE = 0x0F;
    public static final int PID_FUEL_LEVEL = 0x2F;
    public static final int PID_MAF = 0x10;
    public static final int PID_OIL = 0x5C;

    private Elm327() {
    }

    public static String pidCommand(int pid) {
        return String.format(Locale.US, "01%02X", pid);
    }

    /**
     * Extrae los bytes de datos de una respuesta positiva "41 PID ...".
     * Devuelve null si no hay respuesta o es negativa.
     */
    public static int[] parsePid(String raw, int pid) {
        if (raw == null || raw.length() == 0) return null;
        String s = raw.toUpperCase(Locale.US);
        String needle = String.format(Locale.US, "41\\s*%02X", pid);
        Pattern p = Pattern.compile("(?:^|[^0-9A-F])" + needle
                + "((?:\\s*[0-9A-F]{2}){1,12})");
        Matcher m = p.matcher(s);
        if (!m.find()) return null;
        String bytes = m.group(1).replaceAll("\\s+", "");
        if (bytes.length() < 2) return null;
        int count = Math.min(12, bytes.length() / 2);
        int[] out = new int[count];
        for (int i = 0; i < count; i++) {
            out[i] = Integer.parseInt(bytes.substring(i * 2, i * 2 + 2), 16);
        }
        return out;
    }

    public static double rpm(int[] data) {
        if (data == null || data.length < 2) return -1;
        return ((data[0] << 8) | data[1]) / 4.0;
    }

    public static double speed(int[] data) {
        if (data == null || data.length < 1) return -1;
        return data[0];
    }

    public static double coolant(int[] data) {
        if (data == null || data.length < 1) return -1;
        return data[0] - 40;
    }

    public static double voltage(int[] data) {
        if (data == null || data.length < 2) return -1;
        return ((data[0] << 8) | data[1]) / 1000.0;
    }

    public static double percent(int[] data) {
        if (data == null || data.length < 1) return -1;
        return data[0] * 100.0 / 255.0;
    }

    public static double maf(int[] data) {
        if (data == null || data.length < 2) return -1;
        return ((data[0] << 8) | data[1]) / 100.0;
    }

    public static double temperature(int[] data) {
        if (data == null || data.length < 1) return -1;
        return data[0] - 40;
    }

    /** Lee los DTC de una respuesta al comando 03. Lista vacía = sin códigos. */
    public static List<String> parseDtcs(String raw) {
        List<String> result = new ArrayList<>();
        if (raw == null) return result;
        String s = raw.toUpperCase(Locale.US);
        Pattern p = Pattern.compile("(?:^|[^0-9A-F])43((?:\\s*[0-9A-F]{2}){1,16})");
        Matcher m = p.matcher(s);
        if (!m.find()) return result;
        String bytes = m.group(1).replaceAll("\\s+", "");
        for (int i = 0; i + 3 < bytes.length(); i += 4) {
            int a = Integer.parseInt(bytes.substring(i, i + 2), 16);
            int b = Integer.parseInt(bytes.substring(i + 2, i + 4), 16);
            if (a == 0 && b == 0) break;
            result.add(decodeDtc(a, b));
        }
        return result;
    }

    public static String decodeDtc(int a, int b) {
        char system;
        switch ((a >> 6) & 0x03) {
            case 0: system = 'P'; break;
            case 1: system = 'C'; break;
            case 2: system = 'B'; break;
            default: system = 'U'; break;
        }
        int code = ((a & 0x3F) << 8) | b;
        return String.format(Locale.US, "%c%04X", system, code);
    }

    /** "A6" -> "CAN 11/500"; devuelve el texto original si no lo reconoce. */
    public static String describeProtocol(String raw) {
        if (raw == null) return "";
        String s = raw.toUpperCase(Locale.US).replaceAll("[^A-Z0-9]", "");
        if (s.startsWith("ATDPN")) s = s.substring(5);
        if (s.length() >= 2 && s.charAt(0) == 'A') {
            switch (s.charAt(1)) {
                case '0': return "Auto";
                case '1': return "SAE J1850 PWM";
                case '2': return "SAE J1850 VPW";
                case '3': return "ISO 9141-2";
                case '4': return "ISO 14230-4 (KWP 5 baud)";
                case '5': return "ISO 14230-4 (KWP rápido)";
                case '6': return "CAN 11 bits / 500 kbps";
                case '7': return "CAN 29 bits / 500 kbps";
                case '8': return "CAN 11 bits / 250 kbps";
                case '9': return "CAN 29 bits / 250 kbps";
                default: break;
            }
        }
        if (s.startsWith("6")) return "CAN 11 bits / 500 kbps";
        if (s.startsWith("7")) return "CAN 29 bits / 500 kbps";
        if (s.startsWith("8")) return "CAN 11 bits / 250 kbps";
        if (s.startsWith("9")) return "CAN 29 bits / 250 kbps";
        return raw.trim();
    }

    public static boolean isNoData(String raw) {
        if (raw == null) return true;
        String s = raw.toUpperCase(Locale.US);
        return s.contains("NO DATA") || s.contains("UNABLE TO CONNECT")
                || s.contains("CAN ERROR") || s.contains("BUS ERROR")
                || s.contains("STOPPED") || s.contains("ERROR") || s.contains("?");
    }
}
