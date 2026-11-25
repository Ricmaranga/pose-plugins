package it.bamboo.polls;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Durations typed by admins ({@code "1d 12h"}, {@code "30m"}) and shown to players ({@code "1d 4h"}). */
public final class TimeText {

    private static final Pattern PART = Pattern.compile("(\\d+)\\s*([smhdw])");

    private TimeText() {
    }

    /**
     * @return milliseconds; 0 for {@code none}, {@code never}, {@code 0} (no end); -1 when it isn't a duration
     */
    public static long parse(String text) {
        if (text == null) return -1;
        String t = text.trim().toLowerCase(Locale.ROOT);
        if (t.equals("none") || t.equals("never") || t.equals("0") || t.equals("-")) return 0;
        Matcher m = PART.matcher(t);
        long total = 0;
        int pos = 0;
        try {
            while (pos < t.length()) {
                if (Character.isWhitespace(t.charAt(pos))) {
                    pos++;
                    continue;
                }
                if (!m.find(pos) || m.start() != pos) return -1;
                long unit = switch (m.group(2)) {
                    case "s" -> 1000L;
                    case "m" -> 60_000L;
                    case "h" -> 3_600_000L;
                    case "d" -> 86_400_000L;
                    default -> 604_800_000L;
                };
                total = Math.addExact(total, Math.multiplyExact(Long.parseLong(m.group(1)), unit));
                pos = m.end();
            }
        } catch (ArithmeticException | NumberFormatException e) {
            return -1;
        }
        return total > 0 ? total : -1;
    }

    /** The two largest units: {@code "2d 5h"}, {@code "3h 12m"}, {@code "45s"}. */
    public static String format(long ms) {
        long s = Math.max(0, ms / 1000);
        long d = s / 86400, h = s % 86400 / 3600, m = s % 3600 / 60, sec = s % 60;
        if (d > 0) return h > 0 ? d + "d " + h + "h" : d + "d";
        if (h > 0) return m > 0 ? h + "h " + m + "m" : h + "h";
        if (m > 0) return sec > 0 && m < 10 ? m + "m " + sec + "s" : m + "m";
        return sec + "s";
    }
}
