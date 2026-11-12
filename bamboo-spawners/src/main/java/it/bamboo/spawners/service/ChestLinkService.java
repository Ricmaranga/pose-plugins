package it.bamboo.spawners.service;

import it.bamboo.core.util.BlockPos;
import it.bamboo.spawners.BambooSpawners;
import it.bamboo.spawners.model.SpawnerData;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.Chest;
import org.bukkit.block.Container;
import org.bukkit.block.DoubleChest;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Chest output for virtual-storage spawners.
 * <p>
 * Linking: the owner clicks "Link chest" and then simply <b>opens</b> the container they want. Opening goes through
 * every protection plugin (WorldGuard, Lands, GriefPrevention, ...), so a player can only link containers they are
 * allowed to open, without BambooSpawners needing any hooks.
 * <p>
 * Delivery: loot goes into the linked container when its chunk is loaded; what doesn't fit (or everything, when the
 * chest is unloaded or gone) goes to the virtual storage instead.
 */
public final class ChestLinkService {

    private record Session(BlockPos spawner, long expiresAt) {
    }

    private final BambooSpawners plugin;
    private final Map<UUID, Session> sessions = new HashMap<>();

    public ChestLinkService(BambooSpawners plugin) {
        this.plugin = plugin;
    }

    public void start(Player player, SpawnerData d) {
        int seconds = plugin.settings().linkTimeoutSeconds;
        Session session = new Session(d.pos(), System.currentTimeMillis() + seconds * 1000L);
        sessions.put(player.getUniqueId(), session);
        plugin.messages().send(player, "chest-link.start", "radius", plugin.settings().chestLinkRadius, "seconds", seconds);
        plugin.tasks().later(() -> {
            if (sessions.get(player.getUniqueId()) == session) {
                sessions.remove(player.getUniqueId());
                if (player.isOnline()) plugin.messages().send(player, "chest-link.timeout");
            }
        }, seconds * 20L);
    }

    public void cancel(UUID player) {
        sessions.remove(player);
    }

    public boolean isLinking(UUID player) {
        return sessions.containsKey(player);
    }

    /** Called when a player in link mode opens an inventory. */
    public void handleOpen(Player player, Inventory inventory) {
        Session s = sessions.get(player.getUniqueId());
        if (s == null) return;
        if (System.currentTimeMillis() > s.expiresAt) {
            sessions.remove(player.getUniqueId());
            return;
        }
        Block block = containerBlock(inventory);
        if (block == null) return; // not a block container (ender chest, crafting...): keep waiting
        if (!plugin.settings().linkContainers.contains(block.getType())) {
            plugin.messages().send(player, "chest-link.invalid-container", "type", plugin.names().material(block.getType()));
            return;
        }
        SpawnerData d = plugin.registry().get(s.spawner);
        sessions.remove(player.getUniqueId());
        if (d == null || !d.hasChestLink()) return;
        int r = plugin.settings().chestLinkRadius;
        if (BlockPos.of(block).distanceSquared(d.pos()) > (double) r * r) {
            plugin.messages().send(player, "chest-link.too-far", "radius", r);
            return;
        }
        d.setLinkedChest(BlockPos.of(block));
        plugin.views().now(d);
        plugin.messages().send(player, "chest-link.linked", "location", BlockPos.of(block).describe());
    }

    private static Block containerBlock(Inventory inventory) {
        InventoryHolder holder = inventory.getHolder();
        if (holder instanceof DoubleChest dc) {
            InventoryHolder left = dc.getLeftSide();
            if (left instanceof Chest chest) return chest.getBlock();
            return null;
        }
        if (holder instanceof Container container) return container.getBlock();
        return null;
    }

    public void unlink(SpawnerData d) {
        d.setLinkedChest(null);
    }

    /**
     * Puts loot into the linked container.
     *
     * @return what did not fit (the caller stores it in the virtual storage)
     */
    public Map<Material, Long> deliver(SpawnerData d, Map<Material, Long> loot) {
        if (!d.hasChestLink() || d.linkedChest() == null || loot.isEmpty()) return loot;
        BlockPos pos = d.linkedChest();
        if (!pos.isLoaded()) return loot;
        Block block = pos.block();
        if (block == null || !plugin.settings().linkContainers.contains(block.getType())) {
            d.setLinkedChest(null); // container gone: unlink so we stop checking every roll
            return loot;
        }
        BlockState state = block.getState();
        if (!(state instanceof Container container)) return loot;
        Inventory inv = container.getInventory(); // live inventory for a placed block state
        Map<Material, Long> leftovers = new LinkedHashMap<>();
        for (Map.Entry<Material, Long> e : loot.entrySet()) {
            Material m = e.getKey();
            long remaining = e.getValue();
            int max = Math.max(1, m.getMaxStackSize());
            while (remaining > 0) {
                int n = (int) Math.min(max, remaining);
                Map<Integer, ItemStack> rest = inv.addItem(new ItemStack(m, n));
                int notAdded = 0;
                for (ItemStack r : rest.values()) notAdded += r.getAmount();
                remaining -= (n - notAdded);
                if (notAdded > 0) break; // container is full for this material
            }
            if (remaining > 0) leftovers.put(m, remaining);
        }
        return leftovers;
    }
}
