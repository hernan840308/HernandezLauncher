package com.hernandez.carlauncher;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Interpreta el texto de la notificación de Waze. Waze no publica una API de
 * navegación para terceros; la notificación es la fuente estable (y funciona
 * también con Waze en segundo plano).
 */
public final class WazeMeta {

    private static final Pattern DISTANCE = Pattern.compile(
            "(?<![0-9])([0-9]{1,4}(?:[.,][0-9])?)\\s*(km|kil[oó]metros?|m|metros?|mi|millas?|ft|pies)\\b",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern DURATION = Pattern.compile(
            "(?<![0-9])([0-9]{1,3})\\s*(min|mins|minutos?|h|hr|horas?)\\b",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern ETA = Pattern.compile(
            "(?:\\bETA\\b|\\bllegada\\b|\\barribo\\b)\\s*:?\\s*([0-9]{1,2}[:.][0-9]{2}\\s*(?:a\\.?\\s?m\\.?|p\\.?\\s?m\\.?|AM|PM)?)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern TIME = Pattern.compile(
            "(?<![0-9])([0-9]{1,2}[:.][0-9]{2}\\s*(?:a\\.?\\s?m\\.?|p\\.?\\s?m\\.?|AM|PM)?)",
            Pattern.CASE_INSENSITIVE);

    public String instruction = "";
    public String detail = "";
    public String distance = "";
    public String duration = "";
    public String eta = "";
    public boolean active;

    private WazeMeta() {
    }

    public static WazeMeta parse(String title, String text, String bigText,
                                 String subText, boolean ongoing, String category) {
        WazeMeta w = new WazeMeta();
        List<String> values = new ArrayList<>();
        add(values, title);
        add(values, text);
        add(values, bigText);
        add(values, subText);

        String all = join(values);
        w.distance = find(DISTANCE, all, 1, 2);
        w.duration = find(DURATION, all, 1, 2);
        w.eta = findEta(all);
        if (w.eta.length() == 0 && subText != null) {
            Matcher tm = TIME.matcher(subText);
            if (tm.find()) w.eta = clean(tm.group(1));
        }

        String instruction = "";
        int bestScore = -1;
        for (String v : values) {
            String s = clean(v);
            if (s.length() == 0) continue;
            if (isMeasurementOnly(s)) continue;
            int score = letters(s) * 2 + Math.min(40, s.length());
            if (s.contains("gira") || s.contains("turn") || s.contains("siga")
                    || s.contains("contin") || s.contains("mant")) {
                score += 30;
            }
            if (score > bestScore) {
                bestScore = score;
                instruction = s;
            }
        }
        if (instruction.length() == 0 && values.size() > 0) {
            instruction = clean(values.get(0));
        }
        w.instruction = instruction;

        List<String> extras = new ArrayList<>();
        for (String v : values) {
            String s = clean(v);
            if (s.length() == 0) continue;
            if (s.equals(instruction)) continue;
            if (s.equals(w.distance) || s.equals(w.duration) || s.equals(w.eta)) continue;
            if (extras.contains(s)) continue;
            extras.add(s);
        }
        StringBuilder detail = new StringBuilder();
        for (String s : extras) {
            if (detail.length() > 0) detail.append(" · ");
            detail.append(s);
            if (detail.length() > 110) break;
        }
        w.detail = detail.toString();
        w.active = ongoing || "navigation".equalsIgnoreCase(category)
                || w.instruction.length() > 0;
        return w;
    }

    public boolean hasData() {
        return instruction.length() > 0 || detail.length() > 0
                || distance.length() > 0 || eta.length() > 0;
    }

    private static void add(List<String> list, String value) {
        String s = clean(value);
        if (s.length() > 0 && !list.contains(s)) list.add(s);
    }

    private static String join(List<String> values) {
        StringBuilder sb = new StringBuilder();
        for (String v : values) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append(v);
        }
        return sb.toString();
    }

    private static String find(Pattern pattern, String value, int... groups) {
        Matcher m = pattern.matcher(value == null ? "" : value);
        if (!m.find()) return "";
        StringBuilder sb = new StringBuilder();
        for (int group : groups) {
            if (group > m.groupCount() || m.group(group) == null) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(m.group(group));
        }
        return clean(sb.toString());
    }

    private static String findEta(String all) {
        Matcher m = ETA.matcher(all);
        if (m.find()) return clean(m.group(1));
        return "";
    }

    private static String clean(String value) {
        if (value == null) return "";
        String s = value.replace('\n', ' ').replaceAll("\\s+", " ").trim();
        s = s.replaceAll("^[·•|\\-–—:]+\\s*", "");
        s = s.replaceAll("\\s*[·•|\\-–—:]+$", "");
        return s.trim();
    }

    private static boolean isMeasurementOnly(String s) {
        String lower = s.toLowerCase(Locale.ROOT);
        return lower.matches("[0-9.,]+\\s*(km|m|mi|ft|pies|min|mins|h|hr|horas?|am|pm)?")
                || lower.matches("(eta|llegada|arribo)\\s*:?\\s*[0-9:., apm]+");
    }

    private static int letters(String s) {
        int n = 0;
        for (int i = 0; i < s.length(); i++) {
            if (Character.isLetter(s.charAt(i))) n++;
        }
        return n;
    }
}
