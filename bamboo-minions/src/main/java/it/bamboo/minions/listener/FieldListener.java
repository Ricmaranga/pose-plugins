package it.bamboo.minions.listener;

import it.bamboo.core.util.BlockPos;
import it.bamboo.minions.BambooMinions;
import it.bamboo.minions.model.Minion;
import it.bamboo.minions.service.MinionView;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.data.type.Farmland;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockFadeEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.MoistureChangeEvent;
import org.bukkit.event.entity.EntityInteractEvent;
import org.bukkit.event.player.PlayerInteractEvent;

/**
 * Minion fields: their farmland stays wet and can't be trampled ({@code field.protect-farmland}), a block placed or
 * broken in one updates its crops at once, and nothing can be built inside a minion.
 */
public final class FieldListener implements Listener {

    private final BambooMinions plugin;

    public FieldListener(BambooMinions plugin) {
        this.plugin = plugin;
    }

    private Minion field(Block b) {
        return plugin.registry().fieldAt(b, plugin.settings().radius());
    }

    private boolean protectedFarmland(Block b) {
        return plugin.settings().protectFarmland() && b.getType() == Material.FARMLAND && field(b) != null;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFade(BlockFadeEvent e) {
        if (protectedFarmland(e.getBlock())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDryOut(MoistureChangeEvent e) {
        if (e.getNewState().getBlockData() instanceof Farmland now && e.getBlock().getBlockData() instanceof Farmland before
                && now.getMoisture() < before.getMoisture() && protectedFarmland(e.getBlock())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onTrample(PlayerInteractEvent e) {
        if (e.getAction() == Action.PHYSICAL && e.getClickedBlock() != null && protectedFarmland(e.getClickedBlock())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMobTrample(EntityInteractEvent e) {
        if (protectedFarmland(e.getBlock())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBuildInside(BlockPlaceEvent e) {
        if (plugin.registry().at(BlockPos.of(e.getBlockPlaced())) != null) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlaced(BlockPlaceEvent e) {
        rescanLater(e.getBlockPlaced());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBroken(BlockBreakEvent e) {
        rescanLater(e.getBlock());
    }

    private void rescanLater(Block b) {
        Minion m = field(b);
        if (m == null) return;
        plugin.tasks().later(() -> {
            MinionView v = plugin.service().view(m);
            if (v == null) return;
            v.rescan();
            plugin.service().changed(m);
        }, 1L);
    }
}
