package it.bamboo.spawners.service;

import it.bamboo.spawners.BambooSpawners;
import it.bamboo.spawners.config.SpawnersSettings;
import it.bamboo.spawners.model.SpawnerData;
import it.bamboo.spawners.model.SpawnerLevel;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.CreatureSpawner;

/**
 * Writes a spawner's level x stack stats onto the real block, so vanilla does the spawning for free.
 * <p>
 * Virtual-storage spawners get an activation range of 0, which switches vanilla spawning off entirely (no mobs,
 * no CPU); their loot comes from {@link VirtualLootTicker}. A range of 0 is safe; a negative one would mean
 * "unlimited" to the server, so we never write one.
 */
public final class SpawnerApplier {

    private final BambooSpawners plugin;

    public SpawnerApplier(BambooSpawners plugin) {
        this.plugin = plugin;
    }

    /** @return false if the block is not loaded or is no longer a spawner. */
    public boolean apply(SpawnerData d) {
        if (!d.pos().isLoaded()) return false;
        Block block = d.pos().block();
        if (block == null || block.getType() != Material.SPAWNER) return false;
        BlockState state = block.getState();
        if (!(state instanceof CreatureSpawner cs)) return false;

        SpawnerSettingsView s = new SpawnerSettingsView(plugin.settings());
        SpawnerLevel lvl = plugin.upgrades().track(d.type()).get(d.level());
        int stack = d.stack();
        int count = lvl.spawnCount();
        int nearby = lvl.maxNearby();
        if (stack > 1) {
            // Stacking multiplies output up to the cap, but never lowers it below the level's own value.
            count = (int) Math.min(Math.max(count, s.maxSpawnCount()), (long) count * stack);
            if (s.scaleNearby()) nearby = (int) Math.min(Math.max(nearby, s.maxNearbyCap()), (long) nearby * stack);
        }
        cs.setSpawnedType(d.type());
        setDelays(cs, lvl.minDelay(), lvl.maxDelay());
        cs.setSpawnCount(Math.max(1, count));
        cs.setMaxNearbyEntities(Math.max(1, nearby));
        cs.setSpawnRange(lvl.spawnRange());
        cs.setRequiredPlayerRange(d.hasVirtualStorage() ? 0 : lvl.playerRange());
        if (cs.getDelay() > lvl.maxDelay()) cs.setDelay(lvl.maxDelay());
        cs.update(true, false);
        d.setAppliedRevision(plugin.upgrades().revision());
        return true;
    }

    /**
     * Bukkit rejects min > max at every intermediate step, so the order matters:
     * raising both above the old max must write max first; otherwise min first.
     */
    static void setDelays(CreatureSpawner cs, int min, int max) {
        int safeMax = Math.max(1, max);
        int safeMin = Math.max(0, Math.min(min, safeMax));
        if (safeMin > cs.getMaxSpawnDelay()) {
            cs.setMaxSpawnDelay(safeMax);
            cs.setMinSpawnDelay(safeMin);
        } else {
            cs.setMinSpawnDelay(safeMin);
            cs.setMaxSpawnDelay(safeMax);
        }
    }

    /** Tiny view so the stack caps are read in one place. */
    private record SpawnerSettingsView(int maxSpawnCount, boolean scaleNearby, int maxNearbyCap) {
        SpawnerSettingsView(SpawnersSettings s) {
            this(s.maxSpawnCount, s.scaleNearbyWithStack, s.maxNearbyCap);
        }
    }
}
