package it.bamboo.core.util;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

/** Number parsing and formatting helpers. All methods are null-safe and never throw on bad input. */
public final class Numbers {

    private static final String[] SUFFIXES = {"", "k", "M", "B", "T", "Q"};

    private Numbers() {
    }

    /** {@code 1234567.5 -> "1,234,567.5"}. At most two decimals, trailing zeros removed. */
    public static String format(double value) {
        // DecimalFormat is not thread-safe, so a new instance per call (cheap compared to message sending).
        DecimalFormat df = new DecimalFormat("#,##0.##", DecimalFormatSymbols.getInstance(Locale.US));
        df.setRoundingMode(RoundingMode.HALF_UP);
        return df.format(value);
    }

    /** {@code 1234567 -> "1.23M"}. Values below 1000 are printed like {@link #format(double)}. */
    public static String compact(double value) {
        double abs = Math.abs(value);
        if (abs < 1000) return format(value);
        int idx = 0;
        while (abs >= 1000 && idx < SUFFIXES.length - 1) {
            abs /= 1000;
            idx++;
        }
        BigDecimal rounded = BigDecimal.valueOf(abs).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros();
        return (value < 0 ? "-" : "") + rounded.toPlainString() + SUFFIXES[idx];
    }

    public static Integer parseInt(String text) {
        if (text == null) return null;
        try {
            return Integer.parseInt(text.trim().replace(",", "").replace("_", ""));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public static Long parseLong(String text) {
        if (text == null) return null;
        try {
            return Long.parseLong(text.trim().replace(",", "").replace("_", ""));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * Parses a decimal number. Accepts {@code 1500}, {@code 1,500}, {@code 1.5k}, {@code 2M}.
     * Rejects NaN and infinities.
     */
    public static Double parseDouble(String text) {
        if (text == null) return null;
        String t = text.trim().replace(",", "").replace("_", "");
        if (t.isEmpty()) return null;
        double multiplier = 1;
        char last = Character.toLowerCase(t.charAt(t.length() - 1));
        switch (last) {
            case 'k' -> multiplier = 1e3;
            case 'm' -> multiplier = 1e6;
            case 'b' -> multiplier = 1e9;
            case 't' -> multiplier = 1e12;
            default -> {
            }
        }
        if (multiplier != 1) t = t.substring(0, t.length() - 1);
        try {
            double d = Double.parseDouble(t) * multiplier;
            return Double.isFinite(d) ? d : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    public static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    /** Multiplies without silently overflowing: saturates at Long.MAX_VALUE / Long.MIN_VALUE. */
    public static long saturatedMultiply(long a, long b) {
        try {
            return Math.multiplyExact(a, b);
        } catch (ArithmeticException overflow) {
            return (a < 0) == (b < 0) ? Long.MAX_VALUE : Long.MIN_VALUE;
        }
    }

    /** Adds without silently overflowing: saturates at Long.MAX_VALUE / Long.MIN_VALUE. */
    public static long saturatedAdd(long a, long b) {
        try {
            return Math.addExact(a, b);
        } catch (ArithmeticException overflow) {
            return a < 0 ? Long.MIN_VALUE : Long.MAX_VALUE;
        }
    }
}
