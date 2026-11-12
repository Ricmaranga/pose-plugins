package it.bamboo.spawners.model;

import org.bukkit.Material;

import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Loot stored inside a spawner: plain materials only ({@code Material -> amount}) plus XP.
 * <p>
 * Why only materials: loot comes from {@code loot.yml}, so nothing with custom meta can ever enter, and selling or
 * taking items cannot be abused with renamed or enchanted copies. The model is the single source of truth;
 * the storage GUI only displays it, so closing/reopening or two viewers cannot duplicate anything.
 * <p>
 * Capacity is counted in inventory slots: an entry uses {@code ceil(amount / maxStackSize)} slots.
 * Main thread only.
 */
public final class VirtualStorage {

    private final Map<Material, Long> items = new HashMap<>();
    private long xp;
    private int capacitySlots;
    private int usedSlotsCache = -1;

    public VirtualStorage(int capacitySlots) {
        this.capacitySlots = Math.max(0, capacitySlots);
    }

    public static long slotsFor(Material material, long amount) {
        if (amount <= 0) return 0;
        int max = Math.max(1, material.getMaxStackSize());
        return (amount + max - 1) / max;
    }

    public int capacity() {
        return capacitySlots;
    }

    public void setCapacity(int slots) {
        this.capacitySlots = Math.max(0, slots);
    }

    public int usedSlots() {
        if (usedSlotsCache < 0) {
            long used = 0;
            for (Map.Entry<Material, Long> e : items.entrySet()) used += slotsFor(e.getKey(), e.getValue());
            usedSlotsCache = (int) Math.min(Integer.MAX_VALUE, used);
        }
        return usedSlotsCache;
    }

    public boolean isFull() {
        return usedSlots() >= capacitySlots;
    }

    public boolean isEmpty() {
        return items.isEmpty() && xp <= 0;
    }

    public boolean hasItems() {
        return !items.isEmpty();
    }

    public long amount(Material material) {
        return items.getOrDefault(material, 0L);
    }

    /** How many more of {@code material} fit: room in its last partial slot plus free slots. */
    public long room(Material material) {
        int max = Math.max(1, material.getMaxStackSize());
        long current = amount(material);
        long partial = current % max == 0 ? 0 : max - (current % max);
        long free = Math.max(0, capacitySlots - usedSlots());
        return partial + free * max;
    }

    /**
     * Air can never be stored. Checked with plain enum comparisons on purpose: since 1.20.5, {@code Material#isAir()}
     * goes through Bukkit's Registry, which needs a running server (it broke the unit tests). Loot materials are already
     * validated when loot.yml is loaded, so this is only a safety net.
     */
    private static boolean isStorable(Material material) {
        return material != null && material != Material.AIR && material != Material.CAVE_AIR && material != Material.VOID_AIR;
    }

    /** @return how many were accepted (the rest does not fit). */
    public long add(Material material, long amount) {
        if (amount <= 0 || !isStorable(material)) return 0;
        long accepted = Math.min(amount, room(material));
        if (accepted <= 0) return 0;
        items.put(material, amount(material) + accepted);
        usedSlotsCache = -1;
        return accepted;
    }

    /** Adds ignoring capacity (used when loading from the database, or after an admin lowered the capacity). */
    public void forceSet(Material material, long amount) {
        if (amount <= 0) items.remove(material);
        else items.put(material, amount);
        usedSlotsCache = -1;
    }

    /** @return how many were actually removed. */
    public long take(Material material, long amount) {
        if (amount <= 0) return 0;
        long current = amount(material);
        long removed = Math.min(current, amount);
        if (removed <= 0) return 0;
        if (removed == current) items.remove(material);
        else items.put(material, current - removed);
        usedSlotsCache = -1;
        return removed;
    }

    /** Snapshot sorted by material name (stable GUI order). */
    public Map<Material, Long> snapshot() {
        Map<Material, Long> out = new LinkedHashMap<>();
        items.entrySet().stream()
                .sorted(Comparator.comparing((Map.Entry<Material, Long> e) -> e.getKey().name()))
                .forEach(e -> out.put(e.getKey(), e.getValue()));
        return out;
    }

    public void clearItems() {
        items.clear();
        usedSlotsCache = -1;
    }

    public long xp() {
        return xp;
    }

    public void addXp(long amount) {
        if (amount > 0) xp = it.bamboo.core.util.Numbers.saturatedAdd(xp, amount);
    }

    public long takeXp(long amount) {
        long removed = Math.min(xp, Math.max(0, amount));
        xp -= removed;
        return removed;
    }

    public void setXp(long xp) {
        this.xp = Math.max(0, xp);
    }
}
