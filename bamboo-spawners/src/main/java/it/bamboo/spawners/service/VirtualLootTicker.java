package it.bamboo.spawners.service;

import it.bamboo.spawners.BambooSpawners;
import it.bamboo.spawners.api.SpawnerInfo;
import it.bamboo.spawners.api.event.VirtualLootGenerateEvent;
import it.bamboo.spawners.config.SpawnersSettings;
import it.bamboo.spawners.model.LootTable;
import it.bamboo.spawners.model.SpawnerData;
import it.bamboo.spawners.model.SpawnerLevel;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Generates loot for virtual-storage spawners on its own timer (vanilla spawning is off for them).
 * <ul>
 *     <li>Only spawners in loaded chunks are "active", so cost scales with what players are near, not with the
 *     total number of spawners on the server.</li>
 *     <li>Each spawner waits a random delay between its level's min and max (like vanilla), and by default only
 *     produces while a player is within its activation range.</li>
 *     <li>Each pass has a time budget; if it runs out, the next pass continues where this one stopped.</li>
 * </ul>
 */
public final class VirtualLootTicker {

    private final BambooSpawners plugin;
    private final List<SpawnerData> active = new ArrayList<>();
    private final Set<SpawnerData> activeSet = new LinkedHashSet<>();
    private int cursor;
    private long tick;
    private BukkitTask task;

    public VirtualLootTicker(BambooSpawners plugin) {
        this.plugin = plugin;
    }

    public void start() {
        stop();
        int interval = plugin.settings().tickInterval;
        task = plugin.tasks().timer(() -> {
            tick += interval;
            pass();
        }, interval, interval);
    }

    public void stop() {
        if (task != null) task.cancel();
        task = null;
    }

    public void activate(SpawnerData d) {
        if (!d.hasVirtualStorage() || !activeSet.add(d)) return;
        active.add(d);
        if (d.nextGeneration() < 0 || d.nextGeneration() < tick) d.setNextGeneration(tick + nextDelay(d));
    }

    public void deactivate(SpawnerData d) {
        if (activeSet.remove(d)) {
            int idx = active.indexOf(d);
            if (idx >= 0) {
                active.remove(idx);
                if (idx < cursor) cursor--;
            }
        }
    }

    public int activeCount() {
        return active.size();
    }

    private long nextDelay(SpawnerData d) {
        SpawnerLevel lvl = plugin.upgrades().track(d.type()).get(d.level());
        int min = lvl.minDelay(), max = lvl.maxDelay();
        return min + (max > min ? ThreadLocalRandom.current().nextInt(max - min + 1) : 0);
    }

    private void pass() {
        if (active.isEmpty()) return;
        SpawnersSettings s = plugin.settings();
        long deadline = System.nanoTime() + s.maxMsPerPass * 1_000_000L;
        Map<UUID, List<Location>> playersByWorld = new HashMap<>();
        int processed = 0;
        int total = active.size();
        while (processed < total && !active.isEmpty()) {
            if (cursor >= active.size()) cursor = 0;
            SpawnerData d = active.get(cursor++);
            processed++;
            try {
                process(d, s, playersByWorld);
            } catch (RuntimeException e) {
                plugin.getLogger().log(java.util.logging.Level.WARNING, "Virtual loot failed for spawner at " + d.pos().describe(), e);
            }
            if (System.nanoTime() > deadline) break;
        }
    }

    private void process(SpawnerData d, SpawnersSettings s, Map<UUID, List<Location>> playersByWorld) {
        if (tick < d.nextGeneration()) return;
        SpawnerLevel lvl = plugin.upgrades().track(d.type()).get(d.level());
        if (s.requirePlayerNearby && !playerNearby(d, lvl.playerRange(), playersByWorld)) return; // wait, don't skip a cycle
        d.setNextGeneration(tick + nextDelay(d));

        boolean chestUsable = d.hasChestLink() && d.linkedChest() != null && d.linkedChest().isLoaded();
        if (s.stopWhenFull && d.storage().isFull() && !chestUsable) return;

        long mobs = (long) lvl.spawnCount() * d.stack();
        LootTable table = plugin.loot().table(d.type());
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        Map<Material, Long> loot = LootRoller.roll(table, mobs, rnd);
        // Drops the owner filtered out are never produced (so they can't fill the storage or the linked chest).
        if (d.hasFilter()) loot.keySet().removeIf(d::isDiscarded);
        long xp = LootRoller.rollXp(table, mobs, rnd);

        VirtualLootGenerateEvent event = new VirtualLootGenerateEvent(
                SpawnerInfo.of(d, plugin.upgrades().track(d.type()).maxLevel()), null, loot, xp);
        Bukkit.getPluginManager().callEvent(event);
        if (event.isCancelled()) return;

        Map<Material, Long> rest = plugin.chestLinks().deliver(d, event.getLoot());
        for (Map.Entry<Material, Long> e : rest.entrySet()) {
            if (e.getKey() != null && e.getValue() != null && e.getValue() > 0) d.storage().add(e.getKey(), e.getValue());
        }
        d.storage().addXp(event.getXp());
        d.markDirty();
        plugin.views().request(d);
    }

    private static boolean playerNearby(SpawnerData d, int range, Map<UUID, List<Location>> cache) {
        List<Location> players = cache.computeIfAbsent(d.pos().world(), id -> {
            World w = Bukkit.getWorld(id);
            if (w == null) return List.of();
            List<Location> list = new ArrayList<>();
            for (Player p : w.getPlayers()) {
                if (!p.isDead() && p.getGameMode() != org.bukkit.GameMode.SPECTATOR) list.add(p.getLocation());
            }
            return list;
        });
        double r2 = (double) range * range;
        for (Location l : players) if (d.pos().distanceSquared(l) <= r2) return true;
        return false;
    }
}
