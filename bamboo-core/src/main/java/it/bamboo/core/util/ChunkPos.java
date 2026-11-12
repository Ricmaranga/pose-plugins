package it.bamboo.core.util;

import org.bukkit.Chunk;

import java.util.Objects;
import java.util.UUID;

/** Immutable chunk position (world UUID + chunk coordinates). */
public record ChunkPos(UUID world, int x, int z) {

    public ChunkPos {
        Objects.requireNonNull(world, "world");
    }

    public static ChunkPos of(Chunk chunk) {
        return new ChunkPos(chunk.getWorld().getUID(), chunk.getX(), chunk.getZ());
    }
}
