package it.bamboo.core.hologram;

import it.bamboo.core.text.Text;
import it.bamboo.core.util.ChunkPos;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.TextDisplay;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * A floating text backed by one non-persistent {@link TextDisplay}.
 * <p>
 * The entity only exists while its chunk is loaded; {@link HologramService} spawns and removes it on chunk
 * load/unload. Because the entity is never saved to disk, a crash cannot leave orphan holograms behind.
 */
public final class Hologram {

    private final HologramService service;
    private final Plugin owner;
    private final UUID id = UUID.randomUUID();
    private Location location;
    private List<String> lines;
    private TextDisplay entity;
    private boolean deleted;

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
        entity = service.spawnEntity(location, render());
    }

    void despawn() {
        if (entity != null) {
            if (entity.isValid()) entity.remove();
            entity = null;
        }
    }
}
