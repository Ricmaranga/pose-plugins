package it.bamboo.minions.listener;

import it.bamboo.minions.BambooMinions;
import it.bamboo.minions.service.MinionItems;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockPlaceEvent;

/**
 * Placing a minion item. The item is a head, so placing it is a normal block placement that land-claim and region
 * plugins check first (they run at lower priorities). If they allow it, the head is cancelled and the minion stands
 * there instead.
 */
public final class PlaceListener implements Listener {

    private final BambooMinions plugin;

    public PlaceListener(BambooMinions plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        MinionItems.Info info = plugin.items().read(e.getItemInHand());
        if (info == null) return;
        e.setCancelled(true); // never the head block itself
        plugin.service().place(e.getPlayer(), info, e.getBlockPlaced(), e.getHand());
    }
}
