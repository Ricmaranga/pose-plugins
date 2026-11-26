package it.bamboo.spawners.service;

import it.bamboo.core.hologram.OwnedHologram;
import it.bamboo.spawners.BambooSpawners;
import it.bamboo.spawners.config.SpawnersSettings;
import it.bamboo.spawners.model.SpawnerData;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.RayTraceResult;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * {@code holograms.mode: LOOK}: a spawner's hologram exists only while a player looks at it, and only that player
 * sees it. It stays for {@code look-linger-seconds} after they look away, then is removed.
 * <p>
 * Why: with ALWAYS, every loaded spawner keeps a text display that every nearby player receives, and virtual
 * spawners update their text every second. Here only the spawners someone is actually reading have one.
 * The cost is one short ray trace per online player every {@value #PERIOD} ticks.
 */
public final class HologramLookTracker implements Listener {

    private static final long PERIOD = 4L;

    private final BambooSpawners plugin;
    /** player -> spawners they looked at recently -> tick they last did. */
    private final Map<UUID, Map<SpawnerData, Long>> seen = new HashMap<>();
    /** Spawners whose hologram this tracker created. */
    private final Set<SpawnerData> shown = new HashSet<>();
    private BukkitTask task;
    private long tick;

    public HologramLookTracker(BambooSpawners plugin) {
        this.plugin = plugin;
    }

    /** (Re)starts for the current settings; stops (and forgets everything) unless holograms are on in LOOK mode. */
    public void start() {
        stop();
        SpawnersSettings s = plugin.settings();
        if (!s.hologramsEnabled || s.hologramMode != SpawnersSettings.HologramMode.LOOK) return;
        task = plugin.tasks().timer(this::pass, PERIOD, PERIOD);
    }

    public void stop() {
        if (task != null) task.cancel();
        task = null;
        for (SpawnerData d : shown) {
            OwnedHologram h = d.hologram();
            if (h != null && !h.isVisibleByDefault()) plugin.views().hide(d); // only the per-player ones it created
        }
        shown.clear();
        seen.clear();
    }

    private void pass() {
        tick += PERIOD;
        long linger = plugin.settings().hologramLingerTicks;
        Set<SpawnerData> wanted = new HashSet<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            Map<SpawnerData, Long> mine = seen.computeIfAbsent(p.getUniqueId(), k -> new HashMap<>());
            SpawnerData target = target(p);
            if (target != null) mine.put(target, tick);
            for (Iterator<Map.Entry<SpawnerData, Long>> it = mine.entrySet().iterator(); it.hasNext(); ) {
                Map.Entry<SpawnerData, Long> e = it.next();
                SpawnerData d = e.getKey();
                if (!plugin.registry().isLive(d) || tick - e.getValue() > linger) {
                    it.remove();
                    OwnedHologram h = d.hologram();
                    if (h != null && !h.isDeleted()) h.hide(p);
                    continue;
                }
                OwnedHologram h = plugin.views().ensure(d);
                if (h == null) continue;
                h.show(p);
                wanted.add(d);
            }
            if (mine.isEmpty()) seen.remove(p.getUniqueId());
        }
        // Holograms nobody is looking at any more are removed entirely.
        for (Iterator<SpawnerData> it = shown.iterator(); it.hasNext(); ) {
            SpawnerData d = it.next();
            if (!wanted.contains(d)) {
                plugin.views().hide(d);
                it.remove();
            }
        }
        shown.addAll(wanted);
    }

    /** The spawner this player looks at within range, ignoring grass, flowers and other passable blocks. */
    private SpawnerData target(Player p) {
        Location eye = p.getEyeLocation();
        RayTraceResult r = p.getWorld().rayTraceBlocks(eye, eye.getDirection(), plugin.settings().hologramLookRange,
                FluidCollisionMode.NEVER, true);
        if (r == null) return null;
        Block b = r.getHitBlock();
        if (b == null || b.getType() != Material.SPAWNER) return null;
        SpawnerData d = plugin.registry().get(b);
        return d != null && plugin.registry().isLive(d) ? d : null;
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        seen.remove(event.getPlayer().getUniqueId());
        for (SpawnerData d : shown) {
            OwnedHologram h = d.hologram();
            if (h != null && !h.isDeleted()) h.hide(event.getPlayer());
        }
    }
}
