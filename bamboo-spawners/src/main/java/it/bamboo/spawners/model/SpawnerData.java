package it.bamboo.spawners.model;

import it.bamboo.core.hologram.Hologram;
import it.bamboo.core.util.BlockPos;
import org.bukkit.entity.EntityType;

import java.util.UUID;

/**
 * One placed spawner block (a stack of {@link #stack()} identical spawners).
 * <p>
 * Mutated only on the main thread. Every setter marks the object dirty; the repository saves dirty spawners
 * in batches, so rapid changes (e.g. loot every few seconds) cost one database write per autosave interval.
 */
public final class SpawnerData {

    private final BlockPos pos;
    private EntityType type;
    private int level;
    private int stack;
    private UUID owner;
    private boolean natural;
    private boolean virtualStorage;
    private boolean chestLink;
    private BlockPos linkedChest;
    private final VirtualStorage storage;

    // runtime-only state
    private transient boolean dirty;
    private transient int appliedRevision = -1;
    private transient long nextGeneration = -1;
    private transient Hologram hologram;

    public SpawnerData(BlockPos pos, EntityType type, int level, int stack, UUID owner, boolean natural) {
        this.pos = pos;
        this.type = type;
        this.level = Math.max(1, level);
        this.stack = Math.max(1, stack);
        this.owner = owner;
        this.natural = natural;
        this.storage = new VirtualStorage(0);
    }

    public BlockPos pos() {
        return pos;
    }

    public EntityType type() {
        return type;
    }

    public void setType(EntityType type) {
        this.type = type;
        dirty = true;
    }

    /** Stored level; may exceed the track's current maximum (callers clamp through the track). */
    public int level() {
        return level;
    }

    public void setLevel(int level) {
        this.level = Math.max(1, level);
        dirty = true;
    }

    public int stack() {
        return stack;
    }

    public void setStack(int stack) {
        this.stack = Math.max(1, stack);
        dirty = true;
    }

    public UUID owner() {
        return owner;
    }

    /** Only {@link it.bamboo.spawners.service.SpawnerRegistry#setOwner} may call this (it keeps the owner index right). */
    public void setOwnerInternal(UUID owner) {
        this.owner = owner;
        dirty = true;
    }

    public boolean isOwner(UUID player) {
        return owner != null && owner.equals(player);
    }

    /** True for dungeon/trial-chamber spawners adopted by the plugin (natural mining rules apply). */
    public boolean natural() {
        return natural;
    }

    public void setNatural(boolean natural) {
        this.natural = natural;
        dirty = true;
    }

    public boolean hasVirtualStorage() {
        return virtualStorage;
    }

    public void setVirtualStorage(boolean v) {
        this.virtualStorage = v;
        dirty = true;
    }

    public boolean hasChestLink() {
        return chestLink;
    }

    public void setChestLink(boolean v) {
        this.chestLink = v;
        dirty = true;
    }

    public BlockPos linkedChest() {
        return linkedChest;
    }

    public void setLinkedChest(BlockPos linkedChest) {
        this.linkedChest = linkedChest;
        dirty = true;
    }

    public VirtualStorage storage() {
        return storage;
    }

    public boolean isDirty() {
        return dirty;
    }

    public void markDirty() {
        dirty = true;
    }

    public void clearDirty() {
        dirty = false;
    }

    public int appliedRevision() {
        return appliedRevision;
    }

    public void setAppliedRevision(int revision) {
        this.appliedRevision = revision;
    }

    public long nextGeneration() {
        return nextGeneration;
    }

    public void setNextGeneration(long tick) {
        this.nextGeneration = tick;
    }

    public Hologram hologram() {
        return hologram;
    }

    public void setHologram(Hologram hologram) {
        this.hologram = hologram;
    }
}
