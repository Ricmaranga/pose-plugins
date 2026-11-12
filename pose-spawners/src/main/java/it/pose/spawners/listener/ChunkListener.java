package it.pose.spawners.listener;

import it.pose.core.util.ChunkPos;
import it.pose.spawners.PoseSpawners;
import it.pose.spawners.model.SpawnerData;
import org.bukkit.Chunk;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;

import java.util.Collection;

/**
 * Activates spawners when their chunk loads and deactivates them when it unloads, so holograms and virtual
 * ticking only cost anything where players actually are.
 */
public final class ChunkListener implements Listener {

    private final PoseSpawners plugin;

    public ChunkListener(PoseSpawners plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onLoad(ChunkLoadEvent e) {
        Collection<SpawnerData> list = plugin.registry().inChunk(ChunkPos.of(e.getChunk()));
        if (list.isEmpty()) return;
        Chunk chunk = e.getChunk();
        // One tick later: block states and entities are fully available, and we don't spawn displays mid-load.
        plugin.tasks().later(() -> {
            if (!chunk.isLoaded()) return;
            for (SpawnerData d : list) {
                if (plugin.registry().isLive(d)) plugin.lifecycle().onLoaded(d);
            }
        }, 1L);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onUnload(ChunkUnloadEvent e) {
        for (SpawnerData d : plugin.registry().inChunk(ChunkPos.of(e.getChunk()))) plugin.lifecycle().onUnloaded(d);
    }
}
