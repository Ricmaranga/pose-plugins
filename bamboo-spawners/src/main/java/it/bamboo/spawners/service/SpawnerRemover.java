package it.bamboo.spawners.service;

import it.bamboo.core.util.ChunkPos;
import it.bamboo.spawners.BambooSpawners;
import it.bamboo.spawners.model.SpawnerData;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntConsumer;

/**
 * Deletes spawners for admins ({@code /spawners remove}): the block, its data, hologram, storage and XP. Nothing
 * drops and no item is given.
 * <p>
 * Many spawners are deleted one chunk per tick, loading the chunk if nobody is near it. Each chunk's spawners lose
 * their block and their data together, so a server stopping halfway leaves the rest whole, never a block without data
 * (which would become a plain vanilla spawner).
 */
public final class SpawnerRemover {

    private final BambooSpawners plugin;

    public SpawnerRemover(BambooSpawners plugin) {
        this.plugin = plugin;
    }

    /** Deletes one spawner now (loading its chunk if needed). */
    public void remove(SpawnerData d) {
        plugin.lifecycle().remove(d);
        Block b = d.pos().block(); // null if its world isn't loaded: then only the data goes
        if (b != null && b.getType() == Material.SPAWNER) b.setType(Material.AIR);
    }

    /**
     * Deletes these spawners, a chunk per tick, then saves.
     *
     * @param done gets how many were deleted (some may have been broken meanwhile)
     */
    public void removeAll(Collection<SpawnerData> spawners, IntConsumer done) {
        Map<ChunkPos, List<SpawnerData>> byChunk = new LinkedHashMap<>();
        for (SpawnerData d : spawners) byChunk.computeIfAbsent(d.pos().chunk(), k -> new ArrayList<>()).add(d);
        Iterator<List<SpawnerData>> chunks = byChunk.values().iterator();
        new BukkitRunnable() {
            private int count;

            @Override
            public void run() {
                if (!plugin.isEnabled()) {
                    cancel();
                    return;
                }
                if (!chunks.hasNext()) {
                    cancel();
                    plugin.flush(false);
                    done.accept(count);
                    return;
                }
                for (SpawnerData d : chunks.next()) {
                    if (plugin.registry().get(d.pos()) != d) continue; // already broken or deleted
                    remove(d);
                    count++;
                }
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }
}
