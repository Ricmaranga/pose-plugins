package it.bamboo.minions.model;

import org.bukkit.Material;

import java.util.random.RandomGenerator;

/** What one harvest gives: between {@code min} and {@code max} of an item, with a chance (1 = every harvest). */
public record Drop(Material item, int min, int max, double chance) {

    public Drop {
        min = Math.max(0, min);
        max = Math.max(min, max);
        chance = Double.isFinite(chance) ? Math.max(0, Math.min(1, chance)) : 1;
    }

    /** How many this harvest gives. */
    public int roll(RandomGenerator rng) {
        if (chance < 1 && rng.nextDouble() >= chance) return 0;
        return min == max ? min : min + rng.nextInt(max - min + 1);
    }

    /** The average per harvest, for menus. */
    public double average() {
        return chance * (min + max) / 2.0;
    }

    /** {@code 2}, {@code "2"}, {@code "0-2"}, {@code "1 - 3"} as {min, max}; null when it is neither. */
    public static int[] parseAmount(Object raw) {
        if (raw instanceof Number n) return n.intValue() < 0 ? null : new int[]{n.intValue(), n.intValue()};
        if (raw == null) return null;
        String text = raw.toString().trim();
        try {
            int dash = text.indexOf('-', 1);
            if (dash < 0) {
                int v = Integer.parseInt(text);
                return v < 0 ? null : new int[]{v, v};
            }
            int a = Integer.parseInt(text.substring(0, dash).trim()), b = Integer.parseInt(text.substring(dash + 1).trim());
            return a < 0 || b < a ? null : new int[]{a, b};
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** {@code 0.02}, {@code "0.02"} or {@code "2%"} as 0..1; {@code def} when missing or not a number. */
    public static double parseChance(Object raw, double def) {
        if (raw instanceof Number n) return clamp(n.doubleValue(), def);
        if (raw == null) return def;
        String text = raw.toString().trim();
        try {
            if (text.endsWith("%")) return clamp(Double.parseDouble(text.substring(0, text.length() - 1).trim()) / 100.0, def);
            return clamp(Double.parseDouble(text), def);
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private static double clamp(double v, double def) {
        return Double.isFinite(v) ? Math.max(0, Math.min(1, v)) : def;
    }
}
