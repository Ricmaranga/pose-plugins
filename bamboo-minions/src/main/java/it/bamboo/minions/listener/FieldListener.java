package it.bamboo.minions.listener;

import it.bamboo.core.util.BlockPos;
import it.bamboo.minions.BambooMinions;
import it.bamboo.minions.model.Field;
import it.bamboo.minions.model.Minion;
import it.bamboo.minions.service.MinionView;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.type.Farmland;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Event;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockFadeEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.MoistureChangeEvent;
import org.bukkit.event.entity.EntityInteractEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerInteractEvent;

/**
 * Minion fields: their farmland stays as it is and can't be trampled ({@code field.protect-farmland}), a block placed
 * or broken in one updates its crops at once (a spot just tilled is planted), nothing can be built inside or on top of
 * a minion, and the carpet it stands on can't be broken while it is there.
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

    /** Nothing in a minion's block, nor on its head. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBuildInside(BlockPlaceEvent e) {
        Block b = e.getBlockPlaced();
        if (plugin.registry().at(BlockPos.of(b)) != null || plugin.registry().at(BlockPos.of(b.getRelative(BlockFace.DOWN))) != null) {
            e.setCancelled(true);
        }
    }

    /** The carpet a minion stands on (in its block) stays while the minion is there. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreakUnderMinion(BlockBreakEvent e) {
        if (plugin.registry().at(BlockPos.of(e.getBlock())) != null) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlaced(BlockPlaceEvent e) {
        rescanLater(e.getBlockPlaced());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBroken(BlockBreakEvent e) {
        rescanLater(e.getBlock());
    }

    /** Tilling with a hoe: the new farmland is planted at once (not at the next look, every 15 seconds). */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onHoe(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK || e.getClickedBlock() == null || e.getItem() == null
                || !e.getItem().getType().name().endsWith("_HOE") || e.useInteractedBlock() == Event.Result.DENY) {
            return;
        }
        rescanLater(e.getClickedBlock());
    }

    /** Water poured or scooped near a field makes its farmland wet or dry. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPour(PlayerBucketEmptyEvent e) {
        rescanAround(e.getBlock());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onScoop(PlayerBucketFillEvent e) {
        rescanAround(e.getBlock());
    }

    private void rescanLater(Block b) {
        Minion m = field(b);
        if (m != null) rescanLater(m);
    }

    private void rescanAround(Block b) {
        for (Minion m : plugin.registry().around(b, plugin.settings().radius() + Field.WATER_REACH)) rescanLater(m);
    }

    private void rescanLater(Minion m) {
        plugin.tasks().later(() -> {
            MinionView v = plugin.service().view(m);
            if (v == null) return;
            v.rescan();
            plugin.service().changed(m);
        }, 1L);
    }
}
