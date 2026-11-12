package it.bamboo.core.util;

/** Formats durations for players: {@code 3725 s -> "1h 2m 5s"}. */
public final class Durations {

    private Durations() {
    }

    public static String formatSeconds(long seconds) {
        if (seconds <= 0) return "0s";
        long d = seconds / 86400, h = (seconds % 86400) / 3600, m = (seconds % 3600) / 60, s = seconds % 60;
        StringBuilder sb = new StringBuilder();
        if (d > 0) sb.append(d).append("d ");
        if (h > 0) sb.append(h).append("h ");
        if (m > 0) sb.append(m).append("m ");
        if (s > 0 || sb.isEmpty()) sb.append(s).append("s");
        return sb.toString().trim();
    }

    /** 20 ticks = 1 second. Sub-second values are shown with one decimal ({@code 0.5s}). */
    public static String formatTicks(long ticks) {
        if (ticks < 20 && ticks > 0) return String.format(java.util.Locale.US, "%.1fs", ticks / 20.0);
        return formatSeconds(ticks / 20);
    }
}
