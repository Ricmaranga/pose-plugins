package it.bamboo.core.util;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;

import java.util.Objects;
import java.util.UUID;

/**
 * Immutable block position (world UUID + coordinates).
 * <p>
 * Used as a map key instead of {@link Location}: Location is mutable, holds a (possibly stale) World
 * reference and compares doubles, which makes it a poor key.
 */
public record BlockPos(UUID world, int x, int y, int z) {

    public BlockPos {
        Objects.requireNonNull(world, "world");
    }

    public static BlockPos of(Block block) {
        return new BlockPos(block.getWorld().getUID(), block.getX(), block.getY(), block.getZ());
    }

    public static BlockPos of(Location location) {
        World w = Objects.requireNonNull(location.getWorld(), "location has no world");
        return new BlockPos(w.getUID(), location.getBlockX(), location.getBlockY(), location.getBlockZ());
    }

    public ChunkPos chunk() {
        return new ChunkPos(world, x >> 4, z >> 4);
    }

    /** @return the Bukkit world, or {@code null} if it is not loaded. */
    public World bukkitWorld() {
        return Bukkit.getWorld(world);
    }

    /** @return true if the world is loaded and the chunk containing this position is loaded. */
    public boolean isLoaded() {
        World w = bukkitWorld();
        return w != null && w.isChunkLoaded(x >> 4, z >> 4);
    }

    /** @return the block, or {@code null} if the world is not loaded. Loads the chunk if needed: check {@link #isLoaded()} first. */
    public Block block() {
        World w = bukkitWorld();
        return w == null ? null : w.getBlockAt(x, y, z);
    }

    /** @return the block centre (x+0.5, y, z+0.5), or {@code null} if the world is not loaded. */
    public Location center() {
        World w = bukkitWorld();
        return w == null ? null : new Location(w, x + 0.5, y, z + 0.5);
    }

    public double distanceSquared(BlockPos other) {
        if (!world.equals(other.world)) return Double.MAX_VALUE;
        double dx = x - other.x, dy = y - other.y, dz = z - other.z;
        return dx * dx + dy * dy + dz * dz;
    }

    public double distanceSquared(Location location) {
        World w = location.getWorld();
        if (w == null || !w.getUID().equals(world)) return Double.MAX_VALUE;
        double dx = (x + 0.5) - location.getX(), dy = (y + 0.5) - location.getY(), dz = (z + 0.5) - location.getZ();
        return dx * dx + dy * dy + dz * dz;
    }

    /** Compact text form {@code uuid;x;y;z}, used in YAML and the database. */
    public String serialize() {
        return world + ";" + x + ";" + y + ";" + z;
    }

    /** Inverse of {@link #serialize()}; returns {@code null} on malformed input instead of throwing. */
    public static BlockPos parse(String text) {
        if (text == null) return null;
        String[] p = text.split(";");
        if (p.length != 4) return null;
        try {
            return new BlockPos(UUID.fromString(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2]), Integer.parseInt(p[3]));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** Human-readable form for messages: {@code world x, y, z}. */
    public String describe() {
        World w = bukkitWorld();
        return (w == null ? world.toString() : w.getName()) + " " + x + ", " + y + ", " + z;
    }
}
