package it.bamboo.spawners.listener;

import it.bamboo.spawners.BambooSpawners;
import it.bamboo.spawners.config.SpawnersSettings;
import it.bamboo.spawners.model.SpawnerData;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.CreatureSpawner;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.SpawnerSpawnEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;

import java.util.Iterator;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/** Explosions, mobs breaking blocks, vanilla spawns of virtual spawners, and chest linking. */
public final class ProtectionListener implements Listener {

    private final BambooSpawners plugin;

    public ProtectionListener(BambooSpawners plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent e) {
        handleExplosion(e.blockList());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent e) {
        handleExplosion(e.blockList());
    }

    private void handleExplosion(List<Block> blocks) {
        SpawnersSettings s = plugin.settings();
        Iterator<Block> it = blocks.iterator();
        while (it.hasNext()) {
            Block b = it.next();
            if (b.getType() != Material.SPAWNER) continue;
            SpawnerData d = plugin.registry().get(b);
            if (d == null) {
                if (s.protectNatural) it.remove();
                continue;
            }
            if (s.explosionMode == SpawnersSettings.ExplosionMode.PROTECT || !plugin.lifecycle().canDestroy(d)) {
                it.remove();
                continue;
            }
            Location center = b.getLocation().add(0.5, 0.5, 0.5);
            if (s.explosionMode == SpawnersSettings.ExplosionMode.DROP) {
                int drops = 0;
                ThreadLocalRandom r = ThreadLocalRandom.current();
                for (int i = 0; i < d.stack(); i++) if (r.nextDouble() * 100 < s.explosionDropChance) drops++;
                ItemStack item = plugin.items().create(d.type(), d.level(), 1);
                while (drops > 0 && center.getWorld() != null) {
                    int n = Math.min(64, drops);
                    ItemStack stack = item.clone();
                    stack.setAmount(n);
                    center.getWorld().dropItemNaturally(center, stack);
                    drops -= n;
                }
            }
            plugin.lifecycle().destroy(d, null, center);
        }
    }

    /** Withers (and other block-changing mobs) must not delete a spawner with its storage. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityChangeBlock(EntityChangeBlockEvent e) {
        if (e.getBlock().getType() == Material.SPAWNER && plugin.registry().get(e.getBlock()) != null) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSpawnerSpawn(SpawnerSpawnEvent e) {
        CreatureSpawner spawner = e.getSpawner();
        if (spawner == null) return;
        SpawnerData d = plugin.registry().get(spawner.getBlock());
        if (d == null) return;
        if (d.hasVirtualStorage()) {
            // Safety net: virtual spawners have activation range 0, so this should never fire.
            e.setCancelled(true);
            return;
        }
        if (plugin.settings().spawnedNoAi && e.getEntity() instanceof LivingEntity living) living.setAI(false);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onInventoryOpen(InventoryOpenEvent e) {
        if (!(e.getPlayer() instanceof Player p)) return;
        if (!plugin.chestLinks().isLinking(p.getUniqueId())) return;
        plugin.chestLinks().handleOpen(p, e.getInventory());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        plugin.chestLinks().cancel(e.getPlayer().getUniqueId());
    }
}
