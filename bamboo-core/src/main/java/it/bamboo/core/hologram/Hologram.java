package it.bamboo.core.hologram;

import it.bamboo.core.text.Text;
import it.bamboo.core.util.ChunkPos;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * A floating text backed by one non-persistent {@link TextDisplay}.
 * <p>
 * The entity only exists while its chunk is loaded; {@link HologramService} spawns and removes it on chunk
 * load/unload. Because the entity is never saved to disk, a crash cannot leave orphan holograms behind.
 * <p>
 * Visible to everyone by default. With {@link #setVisibleByDefault(boolean) setVisibleByDefault(false)} only the
 * players added with {@link #show(Player)} see it (since API 3); {@link #exclude(UUID)} hides it from one player while
 * everyone else sees it (API 8). Both lists survive the entity being respawned and the players logging out and in.
 */
public final class Hologram {

    private final HologramService service;
    private final Plugin owner;
    private final UUID id = UUID.randomUUID();
    private Location location;
    private List<String> lines;
    private TextDisplay entity;
    private boolean deleted;
    private boolean visibleByDefault = true;
    private final Set<UUID> viewers = new HashSet<>();
    private final Set<UUID> excluded = new HashSet<>();

    Hologram(HologramService service, Plugin owner, Location location, List<String> lines) {
        this.service = service;
        this.owner = owner;
        this.location = location.clone();
        this.lines = new ArrayList<>(lines);
    }

    public UUID id() {
        return id;
    }

    public Plugin owner() {
        return owner;
    }

    public Location location() {
        return location.clone();
    }

    public List<String> lines() {
        return List.copyOf(lines);
    }

    ChunkPos chunk() {
        World w = Objects.requireNonNull(location.getWorld());
        return new ChunkPos(w.getUID(), location.getBlockX() >> 4, location.getBlockZ() >> 4);
    }

    /** Updates the text (only touches the entity if the text actually changed). */
    public void setLines(List<String> newLines) {
        if (deleted || newLines.equals(lines)) return;
        this.lines = new ArrayList<>(newLines);
        if (entity != null && entity.isValid()) entity.setText(render());
    }

    /** Moves the hologram (re-indexes it if the chunk changes). */
    public void teleport(Location to) {
        if (deleted) return;
        service.move(this, to.clone());
    }

    void setLocationInternal(Location to) {
        this.location = to;
        if (entity != null && entity.isValid()) entity.teleport(to);
    }

    // ------------------------------------------------------------------ per-player visibility (API 3)

    public boolean isVisibleByDefault() {
        return visibleByDefault;
    }

    /** false = hidden from everyone except the players added with {@link #show(Player)}. */
    public void setVisibleByDefault(boolean visible) {
        if (visible == visibleByDefault) return;
        visibleByDefault = visible;
        if (entity != null && entity.isValid()) {
            entity.setVisibleByDefault(visible);
            if (!visible) for (UUID id : viewers) showTo(Bukkit.getPlayer(id));
        }
    }

    /** Lets this player see the hologram (only matters while it is not visible by default). No-op if already shown. */
    public void show(Player player) {
        if (deleted || player == null || !viewers.add(player.getUniqueId())) return;
        showTo(player);
    }

    /** {@link #show(Player)} by id: also for a player who is offline now, who sees it once they join (API 8). */
    public void show(UUID player) {
        if (deleted || player == null || !viewers.add(player)) return;
        showTo(Bukkit.getPlayer(player));
    }

    /**
     * Hides it from this player while it is visible to everyone else, e.g. the owner of something who sees their own
     * version of the text (API 8). Lasts until {@link #include(UUID)}, also for a player who is offline now.
     */
    public void exclude(UUID player) {
        if (deleted || player == null || !excluded.add(player)) return;
        Player p = Bukkit.getPlayer(player);
        if (p != null && isSpawned()) p.hideEntity(service.core(), entity);
    }

    /** Undoes {@link #exclude(UUID)}. */
    public void include(UUID player) {
        if (player == null || !excluded.remove(player)) return;
        Player p = Bukkit.getPlayer(player);
        if (p != null && isSpawned() && visibleByDefault) p.showEntity(service.core(), entity);
    }

    public void hide(Player player) {
        if (player == null || !viewers.remove(player.getUniqueId())) return;
        if (entity != null && entity.isValid()) player.hideEntity(service.core(), entity);
    }

    public boolean isShownTo(Player player) {
        return player != null && viewers.contains(player.getUniqueId());
    }

    public Set<UUID> viewers() {
        return Set.copyOf(viewers);
    }

    private void showTo(Player player) {
        if (player != null && entity != null && entity.isValid()) player.showEntity(service.core(), entity);
    }

    /**
     * A player joined: whether a player sees an entity is forgotten when they log out, so it is set again here for
     * the players this hologram was shown to or hidden from.
     */
    void rejoined(Player player) {
        if (!isSpawned()) return;
        UUID id = player.getUniqueId();
        if (!visibleByDefault && viewers.contains(id)) player.showEntity(service.core(), entity);
        if (visibleByDefault && excluded.contains(id)) player.hideEntity(service.core(), entity);
    }

    public void delete() {
        if (deleted) return;
        deleted = true;
        despawn();
        service.forget(this);
    }

    public boolean isDeleted() {
        return deleted;
    }

    boolean isSpawned() {
        return entity != null && entity.isValid();
    }

    TextDisplay entity() {
        return entity;
    }

    String render() {
        List<String> visible = new ArrayList<>(lines.size());
        for (String l : lines) if (l != null) visible.add(Text.color(l));
        return String.join("\n", visible);
    }

    void spawn() {
        if (deleted || isSpawned()) return;
        World w = location.getWorld();
        if (w == null || !w.isChunkLoaded(location.getBlockX() >> 4, location.getBlockZ() >> 4)) return;
        entity = service.spawnEntity(location, render(), visibleByDefault, visibleByDefault ? excluded : Set.of());
        if (entity != null && !visibleByDefault) {
            for (UUID id : viewers) showTo(Bukkit.getPlayer(id));
        }
    }

    void despawn() {
        if (entity != null) {
            if (entity.isValid()) entity.remove();
            entity = null;
        }
    }
}
