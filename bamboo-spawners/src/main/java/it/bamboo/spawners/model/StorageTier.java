package it.bamboo.spawners.model;

import org.bukkit.configuration.ConfigurationSection;

/**
 * One storage upgrade, bought separately from the spawner level ({@code upgrades.yml -> storage-upgrades}).
 * A spawner at tier {@code n} has {@code extraSlots} storage slots on top of its level's {@code storage-slots}
 * (both multiplied by the stack size when {@code virtual-storage.capacity-scales-with-stack} is on).
 *
 * @param tier       1-based; tier 0 (no upgrade) has no object
 * @param extraSlots total extra slots at this tier (not added to the previous tier's)
 * @param rule       who may buy it and what it costs; unlock id {@code storage-<tier>}
 */
public record StorageTier(int tier, int extraSlots, AccessRule rule) {

    public static final int MAX_EXTRA_SLOTS = 10_000;

    public StorageTier {
        tier = Math.max(1, tier);
        extraSlots = Math.max(0, Math.min(MAX_EXTRA_SLOTS, extraSlots));
        rule = rule == null ? AccessRule.OPEN : rule;
    }

    public static StorageTier load(int tier, ConfigurationSection s, int previousSlots) {
        if (s == null) return new StorageTier(tier, previousSlots, AccessRule.OPEN);
        return new StorageTier(tier, s.getInt("extra-slots", previousSlots), AccessRule.load(s, AccessRule.OPEN));
    }

    public void save(ConfigurationSection s) {
        s.set("extra-slots", extraSlots);
        rule.save(s);
    }

    public StorageTier withSlots(int slots) {
        return new StorageTier(tier, slots, rule);
    }

    public StorageTier withRule(AccessRule r) {
        return new StorageTier(tier, extraSlots, r);
    }

    public StorageTier withTier(int t) {
        return new StorageTier(t, extraSlots, rule);
    }
}
