package it.bamboo.spawners.model;

import org.bukkit.configuration.ConfigurationSection;

/**
 * Stats of one level plus the rule to reach it from the previous level.
 * <p>
 * Delays are in ticks (20 ticks = 1 second). Vanilla values: delay 200-800, 4 mobs, 6 nearby, range 16, spawn range 4.
 * The rule of level 1 is ignored: level 1 is what every new spawner starts with.
 */
public record SpawnerLevel(int level, int minDelay, int maxDelay, int spawnCount, int maxNearby,
                           int playerRange, int spawnRange, int storageSlots, AccessRule rule) {

    public static final SpawnerLevel VANILLA = new SpawnerLevel(1, 200, 800, 4, 6, 16, 4, 9, AccessRule.OPEN);

    /** Editable stats, with the limits the server accepts. Used by the config loader and the admin editor. */
    public enum Stat {
        MIN_DELAY("min-delay", "Minimum delay (ticks)", 0, 72000, 10),
        MAX_DELAY("max-delay", "Maximum delay (ticks)", 1, 72000, 10),
        SPAWN_COUNT("spawn-count", "Mobs per spawn", 1, 64, 1),
        MAX_NEARBY("max-nearby", "Max nearby mobs", 1, 256, 1),
        PLAYER_RANGE("player-range", "Activation range (blocks)", 1, 128, 1),
        SPAWN_RANGE("spawn-range", "Spawn radius (blocks)", 1, 32, 1),
        STORAGE_SLOTS("storage-slots", "Virtual storage slots", 1, 2700, 9);

        public final String key;
        public final String display;
        public final int min;
        public final int max;
        public final int step;

        Stat(String key, String display, int min, int max, int step) {
            this.key = key;
            this.display = display;
            this.min = min;
            this.max = max;
            this.step = step;
        }
    }

    public int get(Stat stat) {
        return switch (stat) {
            case MIN_DELAY -> minDelay;
            case MAX_DELAY -> maxDelay;
            case SPAWN_COUNT -> spawnCount;
            case MAX_NEARBY -> maxNearby;
            case PLAYER_RANGE -> playerRange;
            case SPAWN_RANGE -> spawnRange;
            case STORAGE_SLOTS -> storageSlots;
        };
    }

    /** Copy with one stat changed, then re-validated (min/max delays are kept consistent). */
    public SpawnerLevel with(Stat stat, int value) {
        int v = Math.max(stat.min, Math.min(stat.max, value));
        int min = minDelay, max = maxDelay;
        if (stat == Stat.MIN_DELAY) {
            min = v;
            if (max < min) max = Math.max(1, min);
        } else if (stat == Stat.MAX_DELAY) {
            max = v;
            if (min > max) min = max;
        }
        return new SpawnerLevel(level,
                min, max,
                stat == Stat.SPAWN_COUNT ? v : spawnCount,
                stat == Stat.MAX_NEARBY ? v : maxNearby,
                stat == Stat.PLAYER_RANGE ? v : playerRange,
                stat == Stat.SPAWN_RANGE ? v : spawnRange,
                stat == Stat.STORAGE_SLOTS ? v : storageSlots,
                rule).validated();
    }

    public SpawnerLevel withRule(AccessRule newRule) {
        return new SpawnerLevel(level, minDelay, maxDelay, spawnCount, maxNearby, playerRange, spawnRange, storageSlots, newRule);
    }

    public SpawnerLevel withLevel(int newLevel) {
        return new SpawnerLevel(newLevel, minDelay, maxDelay, spawnCount, maxNearby, playerRange, spawnRange, storageSlots, rule);
    }

    /** Clamps every value into the range the Bukkit API accepts (e.g. max delay must be > 0 and >= min delay). */
    public SpawnerLevel validated() {
        int max = clamp(maxDelay, Stat.MAX_DELAY);
        int min = Math.min(clamp(minDelay, Stat.MIN_DELAY), max);
        return new SpawnerLevel(Math.max(1, level), min, max,
                clamp(spawnCount, Stat.SPAWN_COUNT), clamp(maxNearby, Stat.MAX_NEARBY),
                clamp(playerRange, Stat.PLAYER_RANGE), clamp(spawnRange, Stat.SPAWN_RANGE),
                clamp(storageSlots, Stat.STORAGE_SLOTS), rule == null ? AccessRule.OPEN : rule);
    }

    private static int clamp(int v, Stat s) {
        return Math.max(s.min, Math.min(s.max, v));
    }

    public static SpawnerLevel load(int level, ConfigurationSection s, SpawnerLevel def) {
        if (s == null) return def.withLevel(level);
        return new SpawnerLevel(level,
                s.getInt(Stat.MIN_DELAY.key, def.minDelay),
                s.getInt(Stat.MAX_DELAY.key, def.maxDelay),
                s.getInt(Stat.SPAWN_COUNT.key, def.spawnCount),
                s.getInt(Stat.MAX_NEARBY.key, def.maxNearby),
                s.getInt(Stat.PLAYER_RANGE.key, def.playerRange),
                s.getInt(Stat.SPAWN_RANGE.key, def.spawnRange),
                s.getInt(Stat.STORAGE_SLOTS.key, def.storageSlots),
                AccessRule.load(s, AccessRule.OPEN)).validated();
    }

    public void save(ConfigurationSection s) {
        for (Stat stat : Stat.values()) s.set(stat.key, get(stat));
        if (level > 1) rule.save(s);
    }
}
