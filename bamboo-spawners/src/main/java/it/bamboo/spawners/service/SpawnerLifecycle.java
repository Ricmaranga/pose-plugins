package it.bamboo.spawners.service;

import it.bamboo.core.BambooCore;
import it.bamboo.core.util.BlockPos;
import it.bamboo.core.util.Players;
import it.bamboo.spawners.BambooSpawners;
import it.bamboo.spawners.config.SpawnersSettings;
import it.bamboo.spawners.gui.SpawnerView;
import it.bamboo.spawners.model.SpawnerData;
import it.bamboo.spawners.model.SpawnerLevel;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.ExperienceOrb;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.Map;
import java.util.UUID;

/**
 * Creation, chunk load/unload and destruction of spawners, in one place so the block listener, explosions,
 * commands and the API all behave the same way.
 */
public final class SpawnerLifecycle {

    private static final int MAX_ORB_XP = 2_000;

    private final BambooSpawners plugin;

    public SpawnerLifecycle(BambooSpawners plugin) {
        this.plugin = plugin;
    }

    /** Registers a new spawner; stats are written one tick later (after the block entity is fully placed). */
    public SpawnerData register(Block block, EntityType type, int level, UUID owner, boolean natural) {
        int max = plugin.upgrades().track(type).maxLevel();
        SpawnerData d = new SpawnerData(BlockPos.of(block), type, Math.min(Math.max(1, level), max), 1, owner, natural);
        d.markDirty();
        plugin.registry().add(d);
        refreshCapacity(d);
        plugin.tasks().later(() -> {
            if (plugin.registry().isLive(d)) onLoaded(d);
        }, 1L);
        return d;
    }

    /** Chunk loaded (or plugin start): validate the block, re-apply stats if config changed, activate, show hologram. */
    public void onLoaded(SpawnerData d) {
        Block block = d.pos().block();
        if (block == null || block.getType() != Material.SPAWNER) {
            // Removed by WorldEdit / another plugin while we weren't looking: drop the stale entry.
            plugin.getLogger().info("Spawner at " + d.pos().describe() + " no longer exists; removing its data.");
            remove(d);
            return;
        }
        refreshCapacity(d);
        if (d.appliedRevision() != plugin.upgrades().revision()) plugin.applier().apply(d);
        if (d.hasVirtualStorage()) plugin.ticker().activate(d);
        plugin.views().show(d);
    }

    public void onUnloaded(SpawnerData d) {
        plugin.ticker().deactivate(d);
        plugin.views().hide(d);
    }

    /** Re-applies stats and storage capacity after a level/stack/feature change, saves and refreshes views now. */
    public void changed(SpawnerData d) {
        reapply(d);
        d.markDirty();
        plugin.views().now(d);
    }

    /** Re-applies config-derived state (after an admin edit or reload) without marking the spawner for saving. */
    public void reapply(SpawnerData d) {
        refreshCapacity(d);
        plugin.applier().apply(d);
        if (d.hasVirtualStorage() && d.pos().isLoaded()) plugin.ticker().activate(d);
        else plugin.ticker().deactivate(d);
        plugin.views().request(d);
    }

    public void refreshCapacity(SpawnerData d) {
        d.storage().setCapacity((int) Math.min(Integer.MAX_VALUE, capacity(d, d.level(), d.storageTier())));
    }

    /** Storage slots for this spawner at {@code level} and storage tier {@code tier} (for "next upgrade" previews too). */
    public long capacity(SpawnerData d, int level, int tier) {
        SpawnerLevel lvl = plugin.upgrades().track(d.type()).get(level);
        long slots = (long) lvl.storageSlots() + plugin.upgrades().extraSlots(tier);
        if (plugin.settings().capacityScalesWithStack) slots *= d.stack();
        return slots;
    }

    /** Removes data, hologram, ticking and open menus; does not touch the block or drop anything. */
    public void remove(SpawnerData d) {
        for (SpawnerView view : BambooCore.get().guis().openOfType(SpawnerView.class)) {
            if (view.data() == d) view.closeView();
        }
        plugin.ticker().deactivate(d);
        plugin.views().hide(d);
        plugin.registry().remove(d.pos());
    }

    /**
     * True if the spawner may be destroyed now under the configured storage rules
     * ({@code BLOCK} refuses while items or XP are stored).
     */
    public boolean canDestroy(SpawnerData d) {
        SpawnersSettings s = plugin.settings();
        if (s.storageOnBreak == SpawnersSettings.BreakContents.BLOCK && d.storage().hasItems()) return false;
        return s.xpOnBreak != SpawnersSettings.BreakContents.BLOCK || d.storage().xp() <= 0;
    }

    /**
     * Removes the spawner and hands out its stored items and XP according to config.
     *
     * @param breaker who broke it (receives GIVE contents), may be null
     * @param at      where DROP contents appear
     */
    public void destroy(SpawnerData d, Player breaker, Location at) {
        remove(d);
        SpawnersSettings s = plugin.settings();
        Map<Material, Long> items = d.storage().snapshot();
        long xp = d.storage().xp();
        d.storage().clearItems();
        d.storage().setXp(0);
        handOut(items, s.storageOnBreak, breaker, at);
        handOutXp(xp, s.xpOnBreak, breaker, at);
    }

    private void handOut(Map<Material, Long> items, SpawnersSettings.BreakContents mode, Player breaker, Location at) {
        if (items.isEmpty() || mode == SpawnersSettings.BreakContents.DELETE) return;
        for (Map.Entry<Material, Long> e : items.entrySet()) {
            long left = e.getValue();
            int max = Math.max(1, e.getKey().getMaxStackSize());
            if (mode == SpawnersSettings.BreakContents.GIVE && breaker != null && breaker.isOnline()) {
                while (left > 0) {
                    int n = (int) Math.min(Integer.MAX_VALUE - max, left);
                    Players.giveOrDrop(breaker, new ItemStack(e.getKey()), n);
                    left -= n;
                }
            } else if (at != null && at.getWorld() != null) {
                World w = at.getWorld();
                while (left > 0) {
                    int n = (int) Math.min(max, left);
                    w.dropItemNaturally(at, new ItemStack(e.getKey(), n));
                    left -= n;
                }
            }
        }
    }

    private void handOutXp(long xp, SpawnersSettings.BreakContents mode, Player breaker, Location at) {
        if (xp <= 0 || mode == SpawnersSettings.BreakContents.DELETE) return;
        if (mode == SpawnersSettings.BreakContents.GIVE && breaker != null && breaker.isOnline()) {
            long left = xp;
            while (left > 0) {
                int n = (int) Math.min(Integer.MAX_VALUE / 2, left);
                breaker.giveExp(n);
                left -= n;
            }
            return;
        }
        if (at == null || at.getWorld() == null) return;
        long left = Math.min(xp, (long) MAX_ORB_XP * 64); // cap the number of orbs; vanilla merges them anyway
        while (left > 0) {
            int n = (int) Math.min(MAX_ORB_XP, left);
            ExperienceOrb orb = at.getWorld().spawn(at, ExperienceOrb.class);
            orb.setExperience(n);
            left -= n;
        }
    }
}
