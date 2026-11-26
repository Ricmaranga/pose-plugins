package it.bamboo.minions.model;

import it.bamboo.core.util.BlockPos;
import it.bamboo.minions.Roman;
import it.bamboo.minions.Words;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Storage, drop amounts, field shapes and the small text helpers. */
class PartsTest {

    @Test
    void storageNeverGoesOverItsCapacity() {
        Storage s = new Storage();
        assertEquals(8, s.add(Material.WHEAT, 8, 10));
        assertEquals(2, s.add(Material.WHEAT_SEEDS, 5, 10));
        assertEquals(0, s.add(Material.WHEAT, 1, 10));
        assertEquals(10, s.total());
        assertEquals(3, s.take(Material.WHEAT, 3));
        assertEquals(2, s.take(Material.WHEAT_SEEDS, 99), "at most what is there");
        assertEquals(5, s.total());
        assertFalse(s.contents().containsKey(Material.WHEAT_SEEDS), "an emptied item is gone");
    }

    @Test
    void storageSurvivesTheDatabaseAndSkipsDamage() {
        Storage s = new Storage();
        s.add(Material.CARROT, 120, 1000);
        s.add(Material.POISONOUS_POTATO, 2, 1000);
        Storage back = Storage.decode(s.encode());
        assertEquals(s.contents(), back.contents());
        assertEquals(122, back.total());
        Storage damaged = Storage.decode("WHEAT:5,NOT_AN_ITEM:3,CARROT:x,:4,POTATO:-2,MELON_SLICE:7");
        assertEquals(12, damaged.total());
        assertEquals(5, damaged.get(Material.WHEAT));
        assertEquals(7, damaged.get(Material.MELON_SLICE));
        assertTrue(Storage.decode("").isEmpty());
        assertTrue(Storage.decode(null).isEmpty());
    }

    @Test
    void amountsAndChancesAcceptWhatAdminsWrite() {
        assertArrayEquals(new int[]{2, 2}, Drop.parseAmount(2));
        assertArrayEquals(new int[]{1, 1}, Drop.parseAmount("1"));
        assertArrayEquals(new int[]{0, 2}, Drop.parseAmount("0-2"));
        assertArrayEquals(new int[]{1, 3}, Drop.parseAmount(" 1 - 3 "));
        assertNull(Drop.parseAmount("3-1"));
        assertNull(Drop.parseAmount("a few"));
        assertNull(Drop.parseAmount(-1));
        assertEquals(0.02, Drop.parseChance("2%", 1), 1e-9);
        assertEquals(0.5, Drop.parseChance(0.5, 1), 1e-9);
        assertEquals(0.25, Drop.parseChance("0.25", 1), 1e-9);
        assertEquals(1, Drop.parseChance(null, 1), 1e-9);
        assertEquals(1, Drop.parseChance("often", 1), 1e-9);
        assertEquals(1, Drop.parseChance(5, 1), 1e-9, "clamped to 100%");
    }

    @Test
    void aFieldIsTheSquareAroundTheMinion() {
        List<int[]> spots = Field.offsets(2);
        assertEquals(24, spots.size());
        assertEquals(24, Field.size(2));
        assertEquals(5, Field.side(2));
        Set<String> seen = new HashSet<>();
        for (int[] o : spots) {
            assertTrue(Math.abs(o[0]) <= 2 && Math.abs(o[1]) <= 2);
            assertFalse(o[0] == 0 && o[1] == 0, "not the minion's own block");
            assertTrue(seen.add(o[0] + "," + o[1]));
        }
        UUID w = UUID.randomUUID();
        BlockPos m = new BlockPos(w, 100, 64, 100);
        assertTrue(Field.contains(m, 2, 102, 64, 98), "a crop spot");
        assertTrue(Field.contains(m, 2, 101, 63, 100), "the soil under one");
        assertFalse(Field.contains(m, 2, 100, 63, 100), "the block the minion stands on");
        assertFalse(Field.contains(m, 2, 100, 64, 100), "the minion itself");
        assertFalse(Field.contains(m, 2, 103, 64, 100));
        assertFalse(Field.contains(m, 2, 101, 65, 100));
    }

    @Test
    void oneWaterBlockUnderTheMinionKeepsTheWholeFieldWet() {
        int radius = 2, span = radius + Field.WATER_REACH;
        boolean[][] water = new boolean[2 * span + 1][2 * span + 1];
        for (int[] o : Field.offsets(radius)) assertFalse(Field.wet(water, span, o[0], o[1]), "no water: dry");
        water[span][span] = true; // the block under its carpet
        for (int[] o : Field.offsets(radius)) assertTrue(Field.wet(water, span, o[0], o[1]));
        // Even a 9x9 field (radius 4) is wet from the middle, like a vanilla farm.
        int big = 4 + Field.WATER_REACH;
        boolean[][] middle = new boolean[2 * big + 1][2 * big + 1];
        middle[big][big] = true;
        for (int[] o : Field.offsets(4)) assertTrue(Field.wet(middle, big, o[0], o[1]));
    }

    @Test
    void farmlandMoreThanFourBlocksFromWaterIsDry() {
        int span = 2 + Field.WATER_REACH;
        boolean[][] water = new boolean[2 * span + 1][2 * span + 1];
        water[span + 6][span] = true; // a stream 6 blocks east of the minion
        assertTrue(Field.wet(water, span, 2, 0), "4 blocks away");
        assertTrue(Field.wet(water, span, 2, -2), "4 away, diagonally too");
        assertFalse(Field.wet(water, span, 1, 0), "5 blocks away");
        assertFalse(Field.wet(water, span, -2, 2));
    }

    @Test
    void fieldsMayTouchButNotOverlap() {
        UUID w = UUID.randomUUID();
        BlockPos a = new BlockPos(w, 0, 64, 0);
        assertTrue(Field.overlaps(a, new BlockPos(w, 4, 64, 0), 2), "would share a column of spots");
        assertFalse(Field.overlaps(a, new BlockPos(w, 5, 64, 0), 2), "side by side");
        assertTrue(Field.overlaps(a, new BlockPos(w, 3, 64, -4), 2));
        assertFalse(Field.overlaps(a, new BlockPos(w, 0, 66, 0), 2), "another floor");
        assertFalse(Field.overlaps(a, new BlockPos(UUID.randomUUID(), 0, 64, 0), 2), "another world");
    }

    @Test
    void tiersAndTexts() {
        assertEquals("I", Roman.of(1));
        assertEquals("IV", Roman.of(4));
        assertEquals("IX", Roman.of(9));
        assertEquals("XIV", Roman.of(14));
        assertEquals("0", Roman.of(0));
        assertEquals("Wheat Seeds", Words.name(Material.WHEAT_SEEDS));
        assertEquals("farmland", Words.either(List.of(Material.FARMLAND)));
        assertEquals("farmland, dirt or grass block", Words.either(List.of(Material.FARMLAND, Material.DIRT, Material.GRASS_BLOCK)));
        assertEquals("24 s", Words.seconds(24));
        assertEquals("21.5 s", Words.seconds(21.5));
        assertEquals("1m 30s", Words.seconds(90));
        assertEquals("15m", Words.duration(15 * 60_000L));
    }

    @Test
    void upgradesSurviveTheDatabaseAndTheItem() {
        java.util.Set<Upgrade> bought = java.util.EnumSet.noneOf(Upgrade.class), on = java.util.EnumSet.noneOf(Upgrade.class);
        Upgrade.decode("auto-sell:on,auto-block:off,teleport:on", bought, on);
        assertEquals(java.util.EnumSet.of(Upgrade.AUTO_SELL, Upgrade.AUTO_BLOCK), bought, "an unknown one is skipped");
        assertEquals(java.util.EnumSet.of(Upgrade.AUTO_SELL), on);
        assertEquals("auto-sell:on,auto-block:off", Upgrade.encode(bought, on));
        assertEquals(java.util.EnumSet.of(Upgrade.AUTO_SMELT, Upgrade.AUTO_SELL), Upgrade.parseList("auto-smelt, auto-sell,nope"));

        Minion m = new Minion(UUID.randomUUID(), UUID.randomUUID(), "Alex", "wheat", 1, new BlockPos(UUID.randomUUID(), 0, 64, 0), 0, null);
        m.unlock(Upgrade.AUTO_BLOCK);
        assertTrue(m.isOn(Upgrade.AUTO_BLOCK), "bought means on");
        m.setOn(Upgrade.AUTO_BLOCK, false);
        m.setOn(Upgrade.AUTO_SMELT, true);
        assertFalse(m.has(Upgrade.AUTO_SMELT), "switching on what wasn't bought does nothing");
        assertEquals("auto-block:off", m.encodeUpgrades());
    }

    @Test
    void blockRecipesAcceptWhatAdminsWrite() {
        assertEquals(new Recipes.Compact(Material.HAY_BLOCK, 9), Recipes.parseCompact("HAY_BLOCK"));
        assertEquals(new Recipes.Compact(Material.SNOW_BLOCK, 4), Recipes.parseCompact("snow_block 4"));
        assertNull(Recipes.parseCompact("none"));
        assertNull(Recipes.parseCompact("HAY_BLOCK lots"));
        assertNull(Recipes.parseCompact("HAY_BLOCK 1"));
        assertNull(Recipes.parseCompact("NOT_A_BLOCK"));
    }

    @Test
    void theFilterIsRememberedAsWhatItThrowsAway() {
        Minion m = new Minion(UUID.randomUUID(), UUID.randomUUID(), "Alex", "wheat", 1, new BlockPos(UUID.randomUUID(), 0, 64, 0), 0, null);
        m.discard(Material.WHEAT_SEEDS, true);
        assertTrue(m.isDiscarded(Material.WHEAT_SEEDS));
        assertFalse(m.isDiscarded(Material.WHEAT), "anything else is kept, also drops added to minions.yml later");
        assertEquals("WHEAT_SEEDS", m.encodeDiscarded());
        assertEquals(java.util.EnumSet.of(Material.WHEAT_SEEDS, Material.POISONOUS_POTATO),
                Minion.decodeItems("WHEAT_SEEDS, poisonous_potato,NOT_AN_ITEM"));
        m.keepAll();
        assertTrue(m.discarded().isEmpty());
    }
}
