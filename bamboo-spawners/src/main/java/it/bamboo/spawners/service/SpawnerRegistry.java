package it.bamboo.spawners.service;

import it.bamboo.core.util.BlockPos;
import it.bamboo.core.util.ChunkPos;
import it.bamboo.spawners.model.SpawnerData;
import org.bukkit.block.Block;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * In-memory index of every BambooSpawners spawner, by position, chunk and owner.
 * <p>
 * The chunk index answers "which spawners are in this chunk?" (holograms, virtual ticking, validation) and the
 * owner index answers "how many spawners does this player have?" (limits) in O(1), without touching the world.
 * Main thread only.
 */
public final class SpawnerRegistry {

    private final Map<BlockPos, SpawnerData> byPos = new HashMap<>();
    private final Map<ChunkPos, Set<SpawnerData>> byChunk = new HashMap<>();
    private final Map<UUID, Set<SpawnerData>> byOwner = new HashMap<>();
    private final Set<BlockPos> pendingDeletes = new LinkedHashSet<>();

    public void add(SpawnerData d) {
        SpawnerData old = byPos.put(d.pos(), d);
        if (old != null) unindex(old);
        byChunk.computeIfAbsent(d.pos().chunk(), k -> new LinkedHashSet<>()).add(d);
        if (d.owner() != null) byOwner.computeIfAbsent(d.owner(), k -> new LinkedHashSet<>()).add(d);
        pendingDeletes.remove(d.pos());
    }

    /** Removes a spawner and queues its database deletion. */
    public SpawnerData remove(BlockPos pos) {
        SpawnerData d = byPos.remove(pos);
        if (d != null) {
            unindex(d);
            pendingDeletes.add(pos);
        }
        return d;
    }

    private void unindex(SpawnerData d) {
        Set<SpawnerData> c = byChunk.get(d.pos().chunk());
        if (c != null) {
            c.remove(d);
            if (c.isEmpty()) byChunk.remove(d.pos().chunk());
        }
        if (d.owner() != null) {
            Set<SpawnerData> o = byOwner.get(d.owner());
            if (o != null) {
                o.remove(d);
                if (o.isEmpty()) byOwner.remove(d.owner());
            }
        }
    }

    public void setOwner(SpawnerData d, UUID owner) {
        if (d.owner() != null) {
            Set<SpawnerData> o = byOwner.get(d.owner());
            if (o != null) {
                o.remove(d);
                if (o.isEmpty()) byOwner.remove(d.owner());
            }
        }
        d.setOwnerInternal(owner);
        if (owner != null && byPos.get(d.pos()) == d) byOwner.computeIfAbsent(owner, k -> new LinkedHashSet<>()).add(d);
    }

    public SpawnerData get(BlockPos pos) {
        return byPos.get(pos);
    }

    public SpawnerData get(Block block) {
        return byPos.get(BlockPos.of(block));
    }

    /** True if {@code d} is still the registered spawner at its position (guards stale GUI references). */
    public boolean isLive(SpawnerData d) {
        return d != null && byPos.get(d.pos()) == d;
    }

    public Collection<SpawnerData> inChunk(ChunkPos chunk) {
        Set<SpawnerData> s = byChunk.get(chunk);
        return s == null ? List.of() : new ArrayList<>(s);
    }

    public List<SpawnerData> ownedBy(UUID owner) {
        Set<SpawnerData> s = byOwner.get(owner);
        return s == null ? List.of() : new ArrayList<>(s);
    }

    /** Number of spawners a player owns; with {@code stackWeighted} a stack of 5 counts as 5. */
    public int countOwned(UUID owner, boolean stackWeighted) {
        Set<SpawnerData> s = byOwner.get(owner);
        if (s == null) return 0;
        if (!stackWeighted) return s.size();
        long total = 0;
        for (SpawnerData d : s) total += d.stack();
        return (int) Math.min(Integer.MAX_VALUE, total);
    }

    public Collection<SpawnerData> all() {
        return Collections.unmodifiableCollection(byPos.values());
    }

    public int size() {
        return byPos.size();
    }

    /** Dirty spawners (their flag is cleared) for the next database write. */
    public List<SpawnerData> drainDirty() {
        List<SpawnerData> out = new ArrayList<>();
        for (SpawnerData d : byPos.values()) {
            if (d.isDirty()) {
                d.clearDirty();
                out.add(d);
            }
        }
        return out;
    }

    public List<BlockPos> drainDeletes() {
        List<BlockPos> out = new ArrayList<>(pendingDeletes);
        pendingDeletes.clear();
        return out;
    }
}
