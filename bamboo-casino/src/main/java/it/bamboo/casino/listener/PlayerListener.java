package it.bamboo.casino.listener;

import it.bamboo.casino.BambooCasino;
import it.bamboo.casino.gui.Menus;
import it.bamboo.core.util.BlockPos;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;

import java.util.UUID;

/**
 * Join: pays money owed (refunds of interrupted rounds) and loads the lobby stats. Quit: ends the player's round,
 * refunds their open coinflips and live bets waiting for a round (a live crash in the air cashes out). Right-clicking a linked block opens its game.
 */
public final class PlayerListener implements Listener {

    /** Economy plugins load the player's account on join too; give them a moment before depositing. */
    private static final long PAY_DELAY_TICKS = 40L;

    private final BambooCasino plugin;

    public PlayerListener(BambooCasino plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        plugin.stats().load(id);
        plugin.tasks().later(() -> {
            Player p = plugin.getServer().getPlayer(id);
            if (p != null) plugin.bank().payOwed(p);
        }, PAY_DELAY_TICKS);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        plugin.sessions().quit(id);
        plugin.coinflips().quit(id);
        plugin.live().quit(id);
        plugin.forget(id);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getHand() != EquipmentSlot.HAND) return;
        Block block = event.getClickedBlock();
        if (block == null || plugin.links().size() == 0) return;
        String target = plugin.links().get(BlockPos.of(block));
        if (target == null) return;
        event.setUseInteractedBlock(Event.Result.DENY);
        event.setUseItemInHand(Event.Result.DENY);
        Player player = event.getPlayer();
        if (!player.hasPermission(BambooCasino.USE_PERMISSION)) {
            plugin.messages().send(player, "command.no-permission");
            return;
        }
        if (!Menus.open(plugin, player, target)) plugin.messages().send(player, "link.broken", "target", target);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        if (plugin.links().size() == 0) return;
        String old = plugin.links().remove(BlockPos.of(event.getBlock()));
        if (old != null) plugin.messages().send(event.getPlayer(), "link.removed-by-break", "target", old);
    }
}
