package it.bamboo.spawners.model;

import org.bukkit.Material;

import java.util.List;

/**
 * What one mob "drops" in virtual mode (from {@code loot.yml}).
 *
 * @param xpMin XP per mob, lower bound (inclusive)
 * @param xpMax XP per mob, upper bound (inclusive)
 */
public record LootTable(int xpMin, int xpMax, List<Drop> drops) {

    public static final LootTable EMPTY = new LootTable(0, 0, List.of());

    public LootTable {
        xpMin = Math.max(0, xpMin);
        xpMax = Math.max(xpMin, xpMax);
        drops = drops == null ? List.of() : List.copyOf(drops);
    }

    /**
     * @param min    amount per successful roll, lower bound (may be 0, like vanilla "0-2 rotten flesh")
     * @param chance percent (0-100) that the drop happens for one mob
     */
    public record Drop(Material material, int min, int max, double chance) {
        public Drop {
            min = Math.max(0, min);
            max = Math.max(min, max);
            chance = Math.max(0, Math.min(100, chance));
        }
    }
}
