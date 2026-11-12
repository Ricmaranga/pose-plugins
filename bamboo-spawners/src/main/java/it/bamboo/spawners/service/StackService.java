package it.bamboo.spawners.service;

import it.bamboo.spawners.BambooSpawners;
import it.bamboo.spawners.api.SpawnerInfo;
import it.bamboo.spawners.api.event.SpawnerStackEvent;
import it.bamboo.spawners.config.SpawnersSettings;
import it.bamboo.spawners.model.SpawnerData;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/**
 * Adding spawner items to a placed spawner.
 * <p>
 * Levels must match by default. If {@code stacking.require-same-level} is false, an item may still only join a
 * stack of the same or <i>lower</i> level, so stacking can never be used to upgrade spawners for free.
 */
public final class StackService {

    public enum Result {OK, DISABLED, NO_PERMISSION, DIFFERENT_TYPE, DIFFERENT_LEVEL, FULL, LIMIT, NOT_OWNER, CANCELLED, NOT_A_SPAWNER}

    private final BambooSpawners plugin;

    public StackService(BambooSpawners plugin) {
        this.plugin = plugin;
    }

    public Result stack(Player p, SpawnerData d) {
        SpawnersSettings s = plugin.settings();
        if (!s.stackingEnabled) return Result.DISABLED;
        if (!p.hasPermission("bbspawners.stack")) return Result.NO_PERMISSION;
        if (!plugin.upgradeService().canManage(p, d)) return Result.NOT_OWNER;

        ItemStack hand = p.getInventory().getItemInMainHand();
        SpawnerItems.Info info = plugin.items().read(hand);
        if (info == null) return Result.NOT_A_SPAWNER;
        if (info.type() != d.type()) return Result.DIFFERENT_TYPE;
        int max = plugin.upgrades().track(d.type()).maxLevel();
        int itemLevel = Math.min(info.level(), max);
        int targetLevel = Math.min(d.level(), max);
        if (s.requireSameLevel ? itemLevel != targetLevel : itemLevel < targetLevel) return Result.DIFFERENT_LEVEL;

        int room = plugin.limits().maxStack(p) - d.stack();
        if (room <= 0) return Result.FULL;
        int amount = Math.min(room, s.addWholeHand ? hand.getAmount() : 1);
        if (amount <= 0) return Result.FULL;
        if (s.countStacked && d.isOwner(p.getUniqueId()) && !plugin.limits().canAdd(p, amount)) return Result.LIMIT;

        SpawnerStackEvent event = new SpawnerStackEvent(SpawnerInfo.of(d, max), p, amount);
        Bukkit.getPluginManager().callEvent(event);
        if (event.isCancelled()) return Result.CANCELLED;

        if (p.getGameMode() != GameMode.CREATIVE) {
            // Re-read the hand right before removing: it is the same tick, but never trust a stale reference.
            ItemStack current = p.getInventory().getItemInMainHand();
            if (!current.isSimilar(hand) || current.getAmount() < amount) return Result.NOT_A_SPAWNER;
            current.setAmount(current.getAmount() - amount);
            p.getInventory().setItemInMainHand(current.getAmount() <= 0 ? null : current);
        }
        if (d.owner() == null && s.claimOnPurchase) plugin.registry().setOwner(d, p.getUniqueId());
        d.setStack(d.stack() + amount);
        plugin.lifecycle().changed(d);
        plugin.messages().send(p, "stack.added", "amount", amount, "stack", d.stack(), "max", plugin.limits().maxStack(p));
        return Result.OK;
    }
}
