package com.hernandez.carlauncher;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Utilidades puras (sin Android) para interpretar los metadatos de la radio.
 * Se usan tanto en la app como en las pruebas de escritorio.
 */
public final class RadioMeta {

    private static final Pattern FM = Pattern.compile(
            "(?<![0-9])(8[7-9][.,][0-9]|9[0-9][.,][0-9]|10[0-8][.,][0-9])\\s*(?:mhz|fm)?",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern AM = Pattern.compile(
            "(?<![0-9])([5-9][0-9]{2}|1[0-6][0-9]{2})\\s*(?:khz|am|mw)\\b",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern SEPARATORS = Pattern.compile(
            "\\s*[-–—|·•:]\\s*$|^\\s*[-–—|·•:]\\s*");

    private RadioMeta() {
    }

    /** Devuelve la frecuencia en MHz/kHz, o -1 si no se encuentra. */
    public static double findFrequency(String... texts) {
        if (texts == null) return -1;
        for (String text : texts) {
            if (text == null || text.length() == 0) continue;
            Matcher fm = FM.matcher(text);
            if (fm.find()) {
                try {
                    return Double.parseDouble(fm.group(1).replace(',', '.'));
                } catch (NumberFormatException ignored) {
                }
            }
        }
        for (String text : texts) {
            if (text == null || text.length() == 0) continue;
            Matcher am = AM.matcher(text);
            if (am.find()) {
                try {
                    return Double.parseDouble(am.group(1));
                } catch (NumberFormatException ignored) {
                }
            }
        }
        return -1;
    }

    public static boolean isFm(double frequency) {
        return frequency >= 87.5 && frequency <= 108.0;
    }

    public static boolean isAm(double frequency) {
        return frequency >= 500 && frequency <= 1700;
    }

    /** FM: 0,1 MHz. AM: 10 kHz. Da la vuelta al llegar al extremo de la banda. */
    public static double step(double frequency, int direction) {
        if (frequency <= 0) return -1;
        if (isAm(frequency)) {
            double next = frequency + (direction >= 0 ? 10 : -10);
            if (next > 1602) next = 531;
            if (next < 531) next = 1602;
            return Math.round(next);
        }
        double next = frequency + (direction >= 0 ? 0.1 : -0.1);
        if (next > 108.0 + 0.001) next = 87.5;
        if (next < 87.5 - 0.001) next = 108.0;
        return Math.round(next * 10.0) / 10.0;
    }

    public static String format(double frequency) {
        if (frequency <= 0) return "";
        if (isAm(frequency)) {
            return String.format(Locale.US, "%.0f", frequency);
        }
        return String.format(Locale.US, "%.1f", frequency);
    }

    public static String band(double frequency) {
        if (frequency <= 0) return "";
        return isAm(frequency) ? "AM" : "FM";
    }

    /**
     * Frecuencia tal como la entrega la radio HCN/Hengchen (Essgoo/Hiword):
     * FM en kHz (99900), FM en unidades de 10 kHz (9990) o AM en kHz (810).
     */
    public static boolean isHcnRawValid(int raw) {
        return (raw >= 64000 && raw <= 108100)
                || (raw >= 6400 && raw <= 10810)
                || (raw >= 520 && raw <= 1710);
    }

    public static double hcnFrequency(int raw) {
        if (raw >= 64000 && raw <= 108100) return raw / 1000.0;
        if (raw >= 6400 && raw <= 10810) return raw / 100.0;
        if (raw >= 520 && raw <= 1710) return raw;
        return -1;
    }

    /**
     * Limpia el nombre de la emisora: quita la frecuencia y las siglas de banda.
     * Devuelve cadena vacía si el texto solo contenía la frecuencia.
     */
    public static String cleanName(String value) {
        if (value == null) return "";
        String s = value;
        s = FM.matcher(s).replaceAll(" ");
        s = AM.matcher(s).replaceAll(" ");
        s = s.replaceAll("(?i)\\b(?:fm|am|mhz|khz|mw|stereo|mono)\\b", " ");
        s = s.replaceAll("\\s+", " ").trim();
        s = SEPARATORS.matcher(s).replaceAll("").trim();
        s = SEPARATORS.matcher(s).replaceAll("").trim();
        if (s.length() < 2) return "";
        boolean onlyPunctuation = true;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (Character.isLetterOrDigit(c)) {
                onlyPunctuation = false;
                break;
            }
        }
        return onlyPunctuation ? "" : s;
    }

    /** Detecta si un paquete o etiqueta parece una app de radio nativa. */
    public static boolean looksLikeRadio(String packageName, String label) {
        String s = ((packageName == null ? "" : packageName) + " "
                + (label == null ? "" : label)).toLowerCase(Locale.ROOT);
        return s.contains("fmradio") || s.contains("fm_radio") || s.contains("fm.radio")
                || s.contains("radio") || s.contains("emisora") || s.contains("tuner");
    }
}
