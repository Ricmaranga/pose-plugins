package it.bamboo.minions;

import it.bamboo.core.util.Durations;
import org.bukkit.Material;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

/** Small text helpers for menus and messages. */
public final class Words {

    private Words() {
    }

    /** {@code WHEAT_SEEDS} → "Wheat Seeds". */
    public static String name(Material m) {
        String[] parts = m.name().toLowerCase(Locale.ROOT).split("_");
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p.isEmpty()) continue;
            if (!sb.isEmpty()) sb.append(' ');
            sb.append(Character.toUpperCase(p.charAt(0))).append(p.substring(1));
        }
        return sb.toString();
    }

    /** "farmland", "dirt or farmland", "dirt, grass block or farmland" (lower case). */
    public static String either(Collection<Material> materials) {
        List<String> names = new ArrayList<>();
        for (Material m : materials) names.add(name(m).toLowerCase(Locale.ROOT));
        if (names.isEmpty()) return "";
        if (names.size() == 1) return names.get(0);
        return String.join(", ", names.subList(0, names.size() - 1)) + " or " + names.get(names.size() - 1);
    }

    /** 24 → "24 s", 21.5 → "21.5 s", 90 → "1m 30s". */
    public static String seconds(double s) {
        if (s >= 60) return Durations.formatSeconds(Math.round(s));
        double r = Math.round(s * 10) / 10.0;
        return (r == Math.floor(r) ? Long.toString((long) r) : String.format(Locale.ROOT, "%.1f", r)) + " s";
    }

    /** Milliseconds as "12m 5s". */
    public static String duration(long ms) {
        return Durations.formatSeconds(Math.max(0, (ms + 999) / 1000));
    }
}
