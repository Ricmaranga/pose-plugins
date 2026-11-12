package it.bamboo.core.update;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Numeric comparison of dotted versions: {@code 2.10.0 > 2.9.3}; text such as {@code -SNAPSHOT} is ignored. */
public final class Versions {

    private static final Pattern NUMBERS = Pattern.compile("\\d+");

    private Versions() {
    }

    /** @return negative if {@code a < b}, 0 if equal, positive if {@code a > b} */
    public static int compare(String a, String b) {
        List<Integer> x = parts(a), y = parts(b);
        int n = Math.max(x.size(), y.size());
        for (int i = 0; i < n; i++) {
            int xi = i < x.size() ? x.get(i) : 0;
            int yi = i < y.size() ? y.get(i) : 0;
            if (xi != yi) return Integer.compare(xi, yi);
        }
        return 0;
    }

    private static List<Integer> parts(String v) {
        List<Integer> out = new ArrayList<>();
        if (v == null) return out;
        Matcher m = NUMBERS.matcher(v);
        while (m.find()) {
            try {
                out.add(Integer.parseInt(m.group()));
            } catch (NumberFormatException e) {
                out.add(Integer.MAX_VALUE);
            }
        }
        return out;
    }
}
