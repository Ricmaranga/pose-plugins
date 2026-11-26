package it.bamboo.minions.listener;

import it.bamboo.core.util.ChunkPos;
import it.bamboo.minions.BambooMinions;
import it.bamboo.minions.model.Minion;
import org.bukkit.Chunk;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.persistence.PersistentDataType;

import java.util.Collection;

/**
 * Minions appear when their chunk loads (adding what they farmed while away) and leave when it unloads, so a minion
 * nobody is near costs nothing.
 */
public final class ChunkListener implements Listener {

    private final BambooMinions plugin;

    public ChunkListener(BambooMinions plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onLoad(ChunkLoadEvent e) {
        Collection<Minion> here = plugin.registry().inChunk(ChunkPos.of(e.getChunk()));
        if (here.isEmpty()) return;
        Chunk chunk = e.getChunk();
        // One tick later: entities added while a chunk is still being set up can be dropped by the server.
        plugin.tasks().later(() -> {
            if (!chunk.isLoaded()) return;
            for (Minion m : here) plugin.service().activate(m);
        }, 1L);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onUnload(ChunkUnloadEvent e) {
        for (Minion m : plugin.registry().inChunk(ChunkPos.of(e.getChunk()))) plugin.service().deactivate(m);
    }

    /** Leftovers of a crash or an old version: minion entities are never saved, so any found loading are stray. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onEntitiesLoad(EntitiesLoadEvent e) {
        for (Entity entity : e.getEntities()) {
            if ((entity instanceof ArmorStand || entity instanceof BlockDisplay)
                    && entity.getPersistentDataContainer().has(plugin.minionKey(), PersistentDataType.STRING)
                    && !plugin.service().isLive(entity)) {
                entity.remove();
            }
        }
    }
}
