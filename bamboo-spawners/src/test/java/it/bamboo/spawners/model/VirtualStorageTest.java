package it.bamboo.spawners.model;

import org.bukkit.Material;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Runs without a server: only call Material methods that don't touch Bukkit's Registry
 * (e.g. getMaxStackSize() is fine, isAir()/isItem() are not on 1.20.5+).
 */
class VirtualStorageTest {

    @Test
    void airIsNeverStored() {
        VirtualStorage s = new VirtualStorage(5);
        assertEquals(0, s.add(Material.AIR, 10));
        assertEquals(0, s.add(Material.CAVE_AIR, 10));
        assertEquals(0, s.add(null, 10));
        assertFalse(s.hasItems());
    }

    @Test
    void slotsRoundUpPerStackSize() {
        assertEquals(0, VirtualStorage.slotsFor(Material.ROTTEN_FLESH, 0));
        assertEquals(1, VirtualStorage.slotsFor(Material.ROTTEN_FLESH, 64));
        assertEquals(2, VirtualStorage.slotsFor(Material.ROTTEN_FLESH, 65));
        assertEquals(2, VirtualStorage.slotsFor(Material.ENDER_PEARL, 17)); // pearls stack to 16
    }

    @Test
    void addRespectsCapacityAndFillsPartialSlotsFirst() {
        VirtualStorage s = new VirtualStorage(2);
        assertEquals(100, s.add(Material.ROTTEN_FLESH, 100)); // 2 slots used (64 + 36)
        assertEquals(28, s.room(Material.ROTTEN_FLESH));       // only the partial slot is left
        assertEquals(0, s.room(Material.BONE));                 // no free slot for a new material
        assertEquals(28, s.add(Material.ROTTEN_FLESH, 1000));   // accepts only what fits
        assertTrue(s.isFull());
        assertEquals(0, s.add(Material.BONE, 5));
    }

    @Test
    void takeRemovesAndFreesSlots() {
        VirtualStorage s = new VirtualStorage(3);
        s.add(Material.BONE, 130);
        assertEquals(3, s.usedSlots());
        assertEquals(100, s.take(Material.BONE, 100));
        assertEquals(30, s.amount(Material.BONE));
        assertEquals(1, s.usedSlots());
        assertEquals(30, s.take(Material.BONE, 999));
        assertFalse(s.hasItems());
    }

    @Test
    void forceSetIgnoresCapacity() {
        VirtualStorage s = new VirtualStorage(1);
        s.forceSet(Material.BONE, 640); // e.g. admin lowered capacity after it was filled
        assertEquals(10, s.usedSlots());
        assertEquals(0, s.add(Material.BONE, 1));
        s.forceSet(Material.BONE, 0);
        assertFalse(s.hasItems());
    }

    @Test
    void xpSaturatesAndTakes() {
        VirtualStorage s = new VirtualStorage(1);
        s.setXp(Long.MAX_VALUE - 1);
        s.addXp(10);
        assertEquals(Long.MAX_VALUE, s.xp());
        assertEquals(Long.MAX_VALUE, s.takeXp(Long.MAX_VALUE));
        assertEquals(0, s.xp());
        assertEquals(0, s.takeXp(5));
    }

    @Test
    void snapshotIsSortedByName() {
        VirtualStorage s = new VirtualStorage(10);
        s.add(Material.ROTTEN_FLESH, 1);
        s.add(Material.BONE, 1);
        assertEquals(Material.BONE, s.snapshot().keySet().iterator().next());
    }
}
