package it.pose.spawners.model;

import java.util.Locale;

/**
 * Who may use an upgrade / feature / shop entry.
 * <ul>
 *     <li>{@link #EVERYONE}: anyone (who can pay the in-game costs, if any).</li>
 *     <li>{@link #PERMISSION}: players with the rule's permission node.</li>
 *     <li>{@link #LOCKED}: players who were granted an unlock with {@code /spawners unlock} (e.g. from a store
 *     like Tebex) or who have {@code posespawners.unlock.<id>}.</li>
 * </ul>
 */
public enum Availability {
    EVERYONE, PERMISSION, LOCKED;

    public Availability next() {
        return values()[(ordinal() + 1) % values().length];
    }

    public static Availability parse(String text, Availability def) {
        if (text == null) return def;
        try {
            return valueOf(text.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return def;
        }
    }
}
