package it.bamboo.spawners.listener;

import it.bamboo.spawners.BambooSpawners;
import it.bamboo.spawners.config.SpawnersSettings;
import it.bamboo.spawners.gui.SpawnerMenu;
import it.bamboo.spawners.model.SpawnerData;
import it.bamboo.spawners.service.StackService;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.block.Block;
import org.bukkit.block.CreatureSpawner;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

import java.util.Locale;

/**
 * Right-clicking a spawner: open its menu, stack a spawner item onto it, or (blocked by default) change its mob
 * with a spawn egg. Changing the mob with an egg would let players buy the cheapest spawner and turn it into the
 * most expensive one, so it needs both the config option and {@code bbspawners.eggchange}.
 */
public final class InteractListener implements Listener {

    private final BambooSpawners plugin;

    public InteractListener(BambooSpawners plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        Block block = e.getClickedBlock();
        if (block == null || block.getType() != Material.SPAWNER) return;
        if (e.useInteractedBlock() == Event.Result.DENY) return; // a protection plugin said no
        Player p = e.getPlayer();
        SpawnersSettings s = plugin.settings();

        // Spawn eggs are checked for BOTH hands: the off-hand event fires separately and could change the mob too.
        ItemStack used = e.getItem();
        if (used != null && used.getType().name().endsWith("_SPAWN_EGG")) {
            handleEgg(e, p, block, used);
            return;
        }
        if (e.getHand() != EquipmentSlot.HAND) return;

        ItemStack hand = p.getInventory().getItemInMainHand();
        boolean holdingSpawner = plugin.items().isSpawnerItem(hand);
        if (holdingSpawner && p.isSneaking() && s.sneakToPlace) return; // place next to it, vanilla style
        if (!holdingSpawner && p.isSneaking() && hand.getType().isBlock() && !hand.getType().isAir()) return; // building

        SpawnerData d = plugin.registry().get(block);
        if (d == null) {
            d = adopt(block);
            if (d == null) return;
        }
        e.setUseInteractedBlock(Event.Result.DENY);
        e.setUseItemInHand(Event.Result.DENY);

        if (holdingSpawner) {
            StackService.Result r = plugin.stacks().stack(p, d);
            switch (r) {
                case OK, CANCELLED -> {
                }
                case DISABLED -> plugin.messages().send(p, "stack.disabled");
                case NO_PERMISSION -> plugin.messages().send(p, "stack.no-permission");
                case DIFFERENT_TYPE -> plugin.messages().send(p, "stack.different-type");
                case DIFFERENT_LEVEL -> plugin.messages().send(p, "stack.different-level");
                case FULL -> plugin.messages().send(p, "stack.full", "max", plugin.limits().maxStack(p));
                case LIMIT -> plugin.messages().send(p, "limits.reached", "limit", plugin.limits().limit(p), "count", plugin.limits().count(p));
                case NOT_OWNER -> notOwner(p, d);
                case NOT_A_SPAWNER -> {
                }
            }
            return;
        }
        if (!p.hasPermission("bbspawners.use")) {
            plugin.messages().send(p, "access.no-use-permission");
            return;
        }
        if (!plugin.upgradeService().canManage(p, d)) {
            notOwner(p, d);
            return;
        }
        new SpawnerMenu(plugin, p, d).open();
    }

    private void notOwner(Player p, SpawnerData d) {
        OfflinePlayer owner = d.owner() == null ? null : Bukkit.getOfflinePlayer(d.owner());
        plugin.messages().send(p, "access.not-owner", "owner", owner == null || owner.getName() == null ? "?" : owner.getName());
    }

    /** Registers a dungeon spawner the first time someone interacts with it (level 1, no owner). */
    private SpawnerData adopt(Block block) {
        SpawnersSettings s = plugin.settings();
        if (!s.adoptNatural) return null;
        if (!(block.getState() instanceof CreatureSpawner cs)) return null;
        EntityType type = cs.getSpawnedType();
        if (type == null || !s.isAllowed(type)) return null;
        return plugin.lifecycle().register(block, type, 1, null, true);
    }

    private void handleEgg(PlayerInteractEvent e, Player p, Block block, ItemStack egg) {
        SpawnersSettings s = plugin.settings();
        EntityType newType = typeOfEgg(egg.getType());
        SpawnerData d = plugin.registry().get(block);
        boolean allowed = s.allowEggChange && p.hasPermission("bbspawners.eggchange")
                && newType != null && s.isAllowed(newType)
                && (d == null || plugin.upgradeService().canManage(p, d));
        if (!allowed) {
            e.setUseItemInHand(Event.Result.DENY);
            e.setUseInteractedBlock(Event.Result.DENY);
            plugin.messages().send(p, "eggs.blocked");
            return;
        }
        if (d == null) return; // unmanaged spawner: vanilla handles it
        SpawnerData target = d;
        // Vanilla changes the block this tick; mirror the new mob into our data on the next tick.
        plugin.tasks().later(() -> {
            if (!plugin.registry().isLive(target) || !(block.getState() instanceof CreatureSpawner cs)) return;
            EntityType now = cs.getSpawnedType();
            if (now != null && now != target.type()) {
                target.setType(now);
                plugin.lifecycle().changed(target);
            }
        }, 1L);
    }

    private static EntityType typeOfEgg(Material egg) {
        String name = egg.name();
        if (!name.endsWith("_SPAWN_EGG")) return null;
        try {
            return EntityType.valueOf(name.substring(0, name.length() - "_SPAWN_EGG".length()).toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return null; // e.g. MOOSHROOM_SPAWN_EGG -> MOOSHROOM exists; odd names fall back to "not allowed"
        }
    }
}
