package it.bamboo.spawners.model;

import java.util.Locale;

/**
 * What one {@code /spawners unlock} grants for a {@link Availability#LOCKED} rule.
 * <ul>
 *     <li>{@link #PLAYER}: a permanent unlock, valid for every spawner the player owns (e.g. a rank perk).</li>
 *     <li>{@link #CREDIT}: one use, consumed when applied to one spawner (e.g. "buy 1 virtual storage").</li>
 * </ul>
 */
public enum UnlockScope {
    PLAYER, CREDIT;

    public UnlockScope next() {
        return this == PLAYER ? CREDIT : PLAYER;
    }

    public static UnlockScope parse(String text, UnlockScope def) {
        if (text == null) return def;
        try {
            return valueOf(text.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return def;
        }
    }
}
