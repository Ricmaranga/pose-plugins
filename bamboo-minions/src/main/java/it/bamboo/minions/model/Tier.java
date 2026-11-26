package it.bamboo.minions.model;

import it.bamboo.core.economy.Price;
import org.bukkit.Material;

/**
 * One minion tier ({@code minions.yml} {@code tiers}): seconds between harvests (before the type's
 * {@code harvest-time}), how many items it stores, what reaching it costs, and the hoe it holds.
 */
public record Tier(int level, double seconds, int storage, Price cost, Material tool) {

    public Tier {
        seconds = Double.isFinite(seconds) ? Math.max(1, seconds) : 30;
        storage = Math.max(1, storage);
        cost = cost == null ? Price.FREE : cost;
        tool = tool == null ? Material.WOODEN_HOE : tool;
    }
}
