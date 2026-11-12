package it.bamboo.spawners.service;

import it.bamboo.spawners.model.LootTable;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LootRollerTest {

    private static final LootTable ZOMBIE = new LootTable(5, 5, List.of(
            new LootTable.Drop(Material.ROTTEN_FLESH, 0, 2, 100),
            new LootTable.Drop(Material.GOLD_INGOT, 1, 1, 2.5)));

    @Test
    void exactPathStaysWithinBounds() {
        SplittableRandom rnd = new SplittableRandom(1);
        for (int i = 0; i < 500; i++) {
            Map<Material, Long> loot = LootRoller.roll(ZOMBIE, 10, rnd);
            long flesh = loot.getOrDefault(Material.ROTTEN_FLESH, 0L);
            assertTrue(flesh >= 0 && flesh <= 20, "flesh " + flesh);
            assertTrue(loot.getOrDefault(Material.GOLD_INGOT, 0L) <= 10);
        }
    }

    @Test
    void approximatePathStaysWithinBoundsAndKeepsTheMean() {
        SplittableRandom rnd = new SplittableRandom(2);
        long mobs = 10_000; // above the exact limit
        double sum = 0;
        int runs = 200;
        for (int i = 0; i < runs; i++) {
            long flesh = LootRoller.roll(ZOMBIE, mobs, rnd).getOrDefault(Material.ROTTEN_FLESH, 0L);
            assertTrue(flesh >= 0 && flesh <= 2 * mobs);
            sum += flesh;
        }
        double mean = sum / runs;
        assertTrue(Math.abs(mean - mobs) < mobs * 0.02, "mean " + mean); // expected 1 per mob
    }

    @Test
    void zeroAndFullChances() {
        LootTable t = new LootTable(0, 0, List.of(
                new LootTable.Drop(Material.BONE, 2, 2, 100),
                new LootTable.Drop(Material.GOLD_INGOT, 1, 1, 0)));
        Map<Material, Long> loot = LootRoller.roll(t, 7, new SplittableRandom(3));
        assertEquals(14L, loot.get(Material.BONE));
        assertTrue(!loot.containsKey(Material.GOLD_INGOT));
        assertEquals(14L, LootRoller.roll(t, 7, new SplittableRandom(4)).get(Material.BONE));
    }

    @Test
    void xpExactForFixedValues() {
        assertEquals(50, LootRoller.rollXp(ZOMBIE, 10, new SplittableRandom(5)));
        assertEquals(0, LootRoller.rollXp(LootTable.EMPTY, 10, new SplittableRandom(5)));
        LootTable range = new LootTable(1, 3, List.of());
        long xp = LootRoller.rollXp(range, 100_000, new SplittableRandom(6));
        assertTrue(xp >= 100_000 && xp <= 300_000);
    }

    @Test
    void noMobsNoLoot() {
        assertTrue(LootRoller.roll(ZOMBIE, 0, new SplittableRandom(7)).isEmpty());
    }
}
