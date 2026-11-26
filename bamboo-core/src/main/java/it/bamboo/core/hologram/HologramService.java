package it.bamboo.core.hologram;

import it.bamboo.core.BambooCore;
import it.bamboo.core.util.ChunkPos;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Chunk-aware TextDisplay holograms for every Bamboo plugin.
 * <p>
 * Cost model: one entity per hologram in a loaded chunk, zero for unloaded ones. Text updates only send a
 * metadata packet when the text actually changed.
 */
public final class HologramService implements Listener {

    private final BambooCore core;
    private final NamespacedKey tagKey;
    private final Map<UUID, Hologram> byId = new ConcurrentHashMap<>();
    private final Map<ChunkPos, Set<Hologram>> byChunk = new ConcurrentHashMap<>();

    private Display.Billboard billboard = Display.Billboard.CENTER;
    private float viewRange = 1.0f;
    private boolean shadow = true;
    private boolean seeThrough = false;
    private Color background; // null = default
    private int lineWidth = 200;

    public HologramService(BambooCore core) {
        this.core = core;
        this.tagKey = new NamespacedKey(core, "hologram");
        reloadSettings();
    }

    public void reloadSettings() {
        ConfigurationSection s = core.getConfig().getConfigurationSection("holograms");
        if (s == null) return;
        try {
            billboard = Display.Billboard.valueOf(s.getString("billboard", "CENTER").toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException e) {
            billboard = Display.Billboard.CENTER;
        }
        viewRange = (float) Math.max(0.1, s.getDouble("view-range", 1.0));
        shadow = s.getBoolean("shadow", true);
        seeThrough = s.getBoolean("see-through", false);
        lineWidth = Math.max(20, s.getInt("line-width", 200));
        background = parseArgb(s.getString("background", "default"));
        for (Hologram h : byId.values()) {
            if (h.isSpawned()) applyStyle(h.entity());
        }
    }

    private static Color parseArgb(String text) {
        if (text == null || text.equalsIgnoreCase("default")) return null;
        String t = text.startsWith("#") ? text.substring(1) : text;
        try {
            long v = Long.parseLong(t, 16);
            if (t.length() <= 6) v |= 0xFF000000L;
            return Color.fromARGB((int) v);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    // ------------------------------------------------------------------ API

    /** Creates a hologram; it appears now if its chunk is loaded, otherwise when the chunk loads. */
    public Hologram create(Plugin owner, Location location, List<String> lines) {
        return create(owner, location, lines, true);
    }

    /**
     * @param visibleByDefault false = nobody sees it until {@link Hologram#show(org.bukkit.entity.Player)} (API 3).
     *                         Set here rather than afterwards, so the entity is never sent to anyone first.
     */
    public Hologram create(Plugin owner, Location location, List<String> lines, boolean visibleByDefault) {
        if (location.getWorld() == null) throw new IllegalArgumentException("location has no world");
        Hologram h = new Hologram(this, owner, location, lines);
        if (!visibleByDefault) h.setVisibleByDefault(false);
        byId.put(h.id(), h);
        byChunk.computeIfAbsent(h.chunk(), k -> ConcurrentHashMap.newKeySet()).add(h);
        h.spawn();
        return h;
    }

    /**
     * A hologram that reads differently for its owner: the owner sees {@code ownerLines}, everyone else
     * {@code othersLines}, e.g. the same plus "Owner: Steve" (API 8). {@code owner} null: one text for everyone.
     *
     * @param visibleByDefault false = nobody sees it until {@link OwnedHologram#show(Player)}
     */
    public OwnedHologram createOwned(Plugin plugin, Location location, UUID owner, List<String> ownerLines,
                                     List<String> othersLines, boolean visibleByDefault) {
        return new OwnedHologram(this, plugin, location, owner, ownerLines, othersLines, visibleByDefault);
    }

    /** Deletes every hologram owned by a plugin (done automatically when it disables). */
    public void removeAll(Plugin owner) {
        for (Hologram h : new ArrayList<>(byId.values())) {
            if (h.owner().equals(owner)) h.delete();
        }
    }

    /** Deletes every hologram (BambooCore shutdown). */
    public void removeAll() {
        for (Hologram h : new ArrayList<>(byId.values())) h.delete();
    }

    public int count() {
        return byId.size();
    }

    // ------------------------------------------------------------------ internals

    void forget(Hologram h) {
        byId.remove(h.id());
        Set<Hologram> set = byChunk.get(h.chunk());
        if (set != null) {
            set.remove(h);
            if (set.isEmpty()) byChunk.remove(h.chunk());
        }
    }

    void move(Hologram h, Location to) {
        Set<Hologram> old = byChunk.get(h.chunk());
        if (old != null) old.remove(h);
        h.setLocationInternal(to);
        byChunk.computeIfAbsent(h.chunk(), k -> ConcurrentHashMap.newKeySet()).add(h);
        if (!h.isSpawned()) h.spawn();
    }

    /**
     * Configured before the entity enters the world, so no player ever receives it half set up, or at all when it is
     * hidden from them ({@code hiddenFrom}: players it must not be shown to while visible by default).
     */
    TextDisplay spawnEntity(Location location, String text, boolean visibleByDefault, Collection<UUID> hiddenFrom) {
        World w = location.getWorld();
        if (w == null) return null;
        return w.spawn(location, TextDisplay.class, td -> {
            td.setPersistent(false);
            td.setVisibleByDefault(visibleByDefault);
            for (UUID id : hiddenFrom) {
                Player p = Bukkit.getPlayer(id);
                if (p != null) p.hideEntity(core, td);
            }
            td.getPersistentDataContainer().set(tagKey, PersistentDataType.BYTE, (byte) 1);
            td.setText(text);
            applyStyle(td);
        });
    }

    BambooCore core() {
        return core;
    }

    private void applyStyle(TextDisplay td) {
        td.setBillboard(billboard);
        td.setViewRange(viewRange);
        td.setShadowed(shadow);
        td.setSeeThrough(seeThrough);
        td.setLineWidth(lineWidth);
        if (background == null) {
            td.setDefaultBackground(true);
        } else {
            td.setDefaultBackground(false);
            td.setBackgroundColor(background);
        }
    }

    // ------------------------------------------------------------------ events

    @EventHandler(priority = EventPriority.MONITOR)
    public void onChunkLoad(ChunkLoadEvent event) {
        Set<Hologram> set = byChunk.get(ChunkPos.of(event.getChunk()));
        if (set == null || set.isEmpty()) return;
        // Spawn one tick later: adding entities while the chunk is still being set up can be ignored by some servers.
        Chunk chunk = event.getChunk();
        Bukkit.getScheduler().runTask(core, () -> {
            if (!chunk.isLoaded()) return;
            for (Hologram h : new ArrayList<>(set)) h.spawn();
        });
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onChunkUnload(ChunkUnloadEvent event) {
        Set<Hologram> set = byChunk.get(ChunkPos.of(event.getChunk()));
        if (set == null) return;
        for (Hologram h : set) h.despawn();
    }

    /** Defensive sweep: removes tagged displays that no live hologram owns (e.g. left by an older version). */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onEntitiesLoad(EntitiesLoadEvent event) {
        Set<UUID> live = new HashSet<>();
        Set<Hologram> set = byChunk.get(ChunkPos.of(event.getChunk()));
        if (set != null) for (Hologram h : set) if (h.isSpawned()) live.add(h.entity().getUniqueId());
        for (Entity e : event.getEntities()) {
            if (e instanceof TextDisplay && e.getPersistentDataContainer().has(tagKey, PersistentDataType.BYTE)
                    && !live.contains(e.getUniqueId())) {
                e.remove();
            }
        }
    }

    /** Who sees which hologram is forgotten when a player logs out: set it again for them. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        for (Hologram h : byId.values()) h.rejoined(event.getPlayer());
    }

    @EventHandler
    public void onPluginDisable(PluginDisableEvent event) {
        removeAll(event.getPlugin());
    }
}
