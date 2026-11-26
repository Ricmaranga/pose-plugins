package it.bamboo.minions.service;

import it.bamboo.core.util.BlockPos;
import it.bamboo.core.util.ChunkPos;
import it.bamboo.minions.model.Field;
import it.bamboo.minions.model.Minion;
import org.bukkit.block.Block;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Every placed minion, by id, place, chunk and owner; and which ones are loaded right now. Main thread only. */
public final class MinionRegistry {

    private final Map<UUID, Minion> byId = new LinkedHashMap<>();
    private final Map<BlockPos, Minion> byPos = new HashMap<>();
    private final Map<ChunkPos, Set<Minion>> byChunk = new HashMap<>();
    private final Map<UUID, List<Minion>> byOwner = new HashMap<>();
    private final Set<Minion> active = new LinkedHashSet<>();

    public void add(Minion m) {
        byId.put(m.id(), m);
        byPos.put(m.pos(), m);
        byChunk.computeIfAbsent(m.pos().chunk(), k -> new LinkedHashSet<>()).add(m);
        byOwner.computeIfAbsent(m.owner(), k -> new ArrayList<>()).add(m);
    }

    public void remove(Minion m) {
        byId.remove(m.id());
        byPos.remove(m.pos());
        active.remove(m);
        Set<Minion> chunk = byChunk.get(m.pos().chunk());
        if (chunk != null) {
            chunk.remove(m);
            if (chunk.isEmpty()) byChunk.remove(m.pos().chunk());
        }
        List<Minion> owned = byOwner.get(m.owner());
        if (owned != null) {
            owned.remove(m);
            if (owned.isEmpty()) byOwner.remove(m.owner());
        }
    }

    public Minion get(UUID id) {
        return id == null ? null : byId.get(id);
    }

    public Minion at(BlockPos pos) {
        return byPos.get(pos);
    }

    public Collection<Minion> all() {
        return Collections.unmodifiableCollection(byId.values());
    }

    public int size() {
        return byId.size();
    }

    public Collection<Minion> inChunk(ChunkPos chunk) {
        Set<Minion> set = byChunk.get(chunk);
        return set == null ? List.of() : new ArrayList<>(set);
    }

    public List<Minion> owned(UUID owner) {
        List<Minion> list = byOwner.get(owner);
        return list == null ? List.of() : new ArrayList<>(list);
    }

    public int count(UUID owner) {
        List<Minion> list = byOwner.get(owner);
        return list == null ? 0 : list.size();
    }

    // ------------------------------------------------------------------ loaded ones

    public boolean isActive(Minion m) {
        return active.contains(m);
    }

    public void setActive(Minion m, boolean on) {
        if (on && byId.containsKey(m.id())) active.add(m);
        else active.remove(m);
    }

    public List<Minion> active() {
        return new ArrayList<>(active);
    }

    // ------------------------------------------------------------------ fields

    /** The minion whose field (crop spots or the soil under them) holds this block, or null. */
    public Minion fieldAt(Block block, int radius) {
        int cx = block.getX() >> 4, cz = block.getZ() >> 4, reach = (radius >> 4) + 1;
        UUID world = block.getWorld().getUID();
        for (int x = cx - reach; x <= cx + reach; x++) {
            for (int z = cz - reach; z <= cz + reach; z++) {
                Set<Minion> set = byChunk.get(new ChunkPos(world, x, z));
                if (set == null) continue;
                for (Minion m : set) {
                    if (Field.contains(m.pos(), radius, block.getX(), block.getY(), block.getZ())) return m;
                }
            }
        }
        return null;
    }

    /**
     * Minions whose field this block can change: within {@code reach} blocks sideways, at the height of their crops or
     * their soil (e.g. water poured near a field, which keeps its farmland wet).
     */
    public List<Minion> around(Block block, int reach) {
        List<Minion> out = new ArrayList<>();
        int cx = block.getX() >> 4, cz = block.getZ() >> 4, chunks = (reach >> 4) + 1;
        UUID world = block.getWorld().getUID();
        for (int x = cx - chunks; x <= cx + chunks; x++) {
            for (int z = cz - chunks; z <= cz + chunks; z++) {
                Set<Minion> set = byChunk.get(new ChunkPos(world, x, z));
                if (set == null) continue;
                for (Minion m : set) {
                    BlockPos p = m.pos();
                    if (Math.abs(block.getX() - p.x()) <= reach && Math.abs(block.getZ() - p.z()) <= reach
                            && block.getY() >= p.y() - 1 && block.getY() <= p.y()) {
                        out.add(m);
                    }
                }
            }
        }
        return out;
    }

    /** Whether a minion at {@code pos} would share field blocks with another one. */
    public boolean overlapsAny(BlockPos pos, int radius) {
        int cx = pos.x() >> 4, cz = pos.z() >> 4, reach = ((2 * radius) >> 4) + 1;
        for (int x = cx - reach; x <= cx + reach; x++) {
            for (int z = cz - reach; z <= cz + reach; z++) {
                Set<Minion> set = byChunk.get(new ChunkPos(pos.world(), x, z));
                if (set == null) continue;
                for (Minion m : set) if (Field.overlaps(m.pos(), pos, radius)) return true;
            }
        }
        return false;
    }
}
