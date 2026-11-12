package it.bamboo.spawners.listener;

import it.bamboo.core.util.Players;
import it.bamboo.spawners.BambooSpawners;
import it.bamboo.spawners.api.SpawnerInfo;
import it.bamboo.spawners.api.event.SpawnerBreakEvent;
import it.bamboo.spawners.api.event.SpawnerPlaceEvent;
import it.bamboo.spawners.config.SpawnersSettings;
import it.bamboo.spawners.model.SpawnerData;
import it.bamboo.spawners.service.SpawnerItems;
import it.bamboo.core.util.BlockPos;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.CreatureSpawner;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.inventory.ItemStack;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Placing and mining spawners.
 * <p>
 * Checks run at {@code HIGH} with {@code ignoreCancelled = true}: if a protection plugin (WorldGuard, Lands,
 * GriefPrevention, ...) already blocked the action, BambooSpawners never sees it. Registration runs at {@code MONITOR},
 * so a spawner is only recorded once no other plugin can cancel the placement any more.
 */
public final class BlockListener implements Listener {

    private final BambooSpawners plugin;

    public BlockListener(BambooSpawners plugin) {
        this.plugin = plugin;
    }

    // ------------------------------------------------------------------ placing

    private SpawnerItems.Info managedItem(BlockPlaceEvent e) {
        if (e.getBlockPlaced().getType() != Material.SPAWNER) return null;
        SpawnerItems.Info info = plugin.items().read(e.getItemInHand());
        if (info == null) return null;
        if (!info.custom() && !plugin.settings().acceptVanillaItems) return null;
        return info;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlaceCheck(BlockPlaceEvent e) {
        SpawnerItems.Info info = managedItem(e);
        if (info == null) return;
        Player p = e.getPlayer();
        if (!plugin.settings().isAllowed(info.type())) {
            e.setCancelled(true);
            plugin.messages().send(p, "place.type-disabled", "type", plugin.names().entity(info.type()));
            return;
        }
        if (!p.hasPermission("bbspawners.place")) {
            e.setCancelled(true);
            plugin.messages().send(p, "place.no-permission");
            return;
        }
        if (!plugin.limits().canAdd(p, 1)) {
            e.setCancelled(true);
            plugin.messages().send(p, "limits.reached", "limit", plugin.limits().limit(p), "count", plugin.limits().count(p));
            return;
        }
        int max = plugin.upgrades().track(info.type()).maxLevel();
        SpawnerInfo preview = new SpawnerInfo(BlockPos.of(e.getBlockPlaced()), info.type(), Math.min(info.level(), max), max, 1,
                p.getUniqueId(), false, false);
        SpawnerPlaceEvent event = new SpawnerPlaceEvent(preview, p);
        Bukkit.getPluginManager().callEvent(event);
        if (event.isCancelled()) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        SpawnerItems.Info info = managedItem(e);
        if (info == null || !plugin.settings().isAllowed(info.type())) return;
        Player p = e.getPlayer();
        SpawnerData d = plugin.lifecycle().register(e.getBlockPlaced(), info.type(), info.level(), p.getUniqueId(), false);
        plugin.messages().send(p, "place.placed", "type", plugin.names().entity(d.type()), "level", d.level(),
                "count", plugin.limits().count(p), "limit", limitText(p));
    }

    private String limitText(Player p) {
        int l = plugin.limits().limit(p);
        return l == Integer.MAX_VALUE ? "∞" : String.valueOf(l);
    }

    // ------------------------------------------------------------------ breaking

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        Block block = e.getBlock();
        if (block.getType() != Material.SPAWNER) return;
        Player p = e.getPlayer();
        SpawnerData d = plugin.registry().get(block);
        if (d == null) {
            breakUnmanaged(e, p, block);
            return;
        }
        SpawnersSettings s = plugin.settings();
        if (s.ownerOnlyBreak && d.owner() != null && !d.isOwner(p.getUniqueId()) && !p.hasPermission("bbspawners.bypass.owner")) {
            e.setCancelled(true);
            plugin.messages().send(p, "mining.not-owner");
            return;
        }
        boolean creative = p.getGameMode() == GameMode.CREATIVE;
        boolean mayMine = d.natural()
                ? s.naturalMineable && p.hasPermission("bbspawners.mine.natural")
                : p.hasPermission("bbspawners.mine");
        boolean toolOk = creative || (s.miningEnabled && mayMine && validTool(p, d.natural() ? s.naturalRequireSilk : s.requireSilkTouch));
        Location center = block.getLocation().add(0.5, 0.5, 0.5);

        if (!toolOk) {
            if (s.protectWithoutTool && !d.natural()) {
                e.setCancelled(true);
                plugin.messages().send(p, "mining.need-tool");
                return;
            }
            // Broken without a valid tool: the block is lost (vanilla behaviour), stored contents are handed out.
            if (!plugin.lifecycle().canDestroy(d)) {
                e.setCancelled(true);
                plugin.messages().send(p, "mining.storage-not-empty");
                return;
            }
            if (!fireBreak(d, p, d.stack())) {
                e.setCancelled(true);
                return;
            }
            plugin.lifecycle().destroy(d, p, center);
            return;
        }

        int amount = (p.isSneaking() && s.sneakBreaksStack) ? d.stack() : 1;
        boolean wholeBlock = amount >= d.stack();
        if (wholeBlock && !plugin.lifecycle().canDestroy(d)) {
            e.setCancelled(true);
            plugin.messages().send(p, "mining.storage-not-empty");
            return;
        }
        if (!fireBreak(d, p, amount)) {
            e.setCancelled(true);
            return;
        }
        double chance = d.natural() ? s.naturalDropChance : s.dropChance;
        int drops = (creative && !s.creativeDrops) ? 0 : roll(amount, chance);

        if (!wholeBlock) {
            e.setCancelled(true); // the block stays with a smaller stack
            d.setStack(d.stack() - amount);
            plugin.lifecycle().changed(d);
        } else {
            e.setDropItems(false);
            if (s.preventVanillaXp) e.setExpToDrop(0);
            plugin.lifecycle().destroy(d, p, center);
        }
        giveSpawners(p, d.type(), d.level(), drops, center);
        if (drops < amount && !(creative && !s.creativeDrops)) {
            plugin.messages().send(p, "mining.lost", "amount", amount - drops);
        }
    }

    /** Dungeon / trial-chamber spawners the plugin never adopted. */
    private void breakUnmanaged(BlockBreakEvent e, Player p, Block block) {
        SpawnersSettings s = plugin.settings();
        if (!s.naturalMineable || !p.hasPermission("bbspawners.mine.natural")) return; // vanilla: breaks, drops XP
        if (!(block.getState() instanceof CreatureSpawner cs)) return;
        EntityType type = cs.getSpawnedType();
        if (type == null || !s.isAllowed(type)) return;
        boolean creative = p.getGameMode() == GameMode.CREATIVE;
        if (!creative && !(s.miningEnabled && validTool(p, s.naturalRequireSilk))) return;
        e.setDropItems(false);
        if (s.preventVanillaXp) e.setExpToDrop(0);
        int drops = (creative && !s.creativeDrops) ? 0 : roll(1, s.naturalDropChance);
        giveSpawners(p, type, 1, drops, block.getLocation().add(0.5, 0.5, 0.5));
    }

    private boolean fireBreak(SpawnerData d, Player p, int amount) {
        SpawnerBreakEvent event = new SpawnerBreakEvent(SpawnerInfo.of(d, plugin.upgrades().track(d.type()).maxLevel()), p, amount);
        Bukkit.getPluginManager().callEvent(event);
        return !event.isCancelled();
    }

    private boolean validTool(Player p, boolean requireSilk) {
        ItemStack tool = p.getInventory().getItemInMainHand();
        if (!plugin.settings().isAllowedTool(tool.getType())) return false;
        return !requireSilk || tool.containsEnchantment(Enchantment.SILK_TOUCH);
    }

    private static int roll(int amount, double chancePercent) {
        if (chancePercent >= 100) return amount;
        if (chancePercent <= 0) return 0;
        int ok = 0;
        ThreadLocalRandom r = ThreadLocalRandom.current();
        for (int i = 0; i < amount; i++) if (r.nextDouble() * 100 < chancePercent) ok++;
        return ok;
    }

    private void giveSpawners(Player p, EntityType type, int level, int amount, Location at) {
        if (amount <= 0) return;
        ItemStack item = plugin.items().create(type, level, 1);
        if (plugin.settings().dropToInventory) {
            Players.giveOrDrop(p, item, amount);
            return;
        }
        int left = amount;
        while (left > 0) {
            int n = Math.min(64, left);
            ItemStack stack = item.clone();
            stack.setAmount(n);
            if (at.getWorld() != null) at.getWorld().dropItemNaturally(at, stack);
            left -= n;
        }
    }
}
