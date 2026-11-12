package it.bamboo.spawners.model;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LevelTrackTest {

    @Test
    void levelsAreRenumberedAndClamped() {
        LevelTrack t = new LevelTrack("default", List.of(SpawnerLevel.VANILLA, SpawnerLevel.VANILLA.withLevel(7)));
        assertEquals(2, t.maxLevel());
        assertEquals(2, t.get(2).level());
        assertEquals(2, t.get(99).level()); // above max = max level
        assertEquals(1, t.get(-3).level());
        assertNull(t.next(2));
        assertEquals(2, t.next(1).level());
    }

    @Test
    void addCopiesTopLevelAndRemoveKeepsLevelOne() {
        LevelTrack t = new LevelTrack("default", List.of(SpawnerLevel.VANILLA));
        SpawnerLevel added = t.addLevel();
        assertEquals(2, added.level());
        assertEquals(2, t.maxLevel());
        assertTrue(t.removeLast());
        assertFalse(t.removeLast()); // a track always keeps level 1
        assertEquals(1, t.maxLevel());
    }

    @Test
    void emptyTrackGetsVanillaLevel() {
        assertEquals(1, new LevelTrack("x", List.of()).maxLevel());
    }

    @Test
    void delayEditsKeepMinBelowMax() {
        SpawnerLevel l = SpawnerLevel.VANILLA; // 200-800
        SpawnerLevel raisedMin = l.with(SpawnerLevel.Stat.MIN_DELAY, 900);
        assertEquals(900, raisedMin.minDelay());
        assertTrue(raisedMin.maxDelay() >= 900);
        SpawnerLevel loweredMax = l.with(SpawnerLevel.Stat.MAX_DELAY, 100);
        assertEquals(100, loweredMax.maxDelay());
        assertTrue(loweredMax.minDelay() <= 100);
    }

    @Test
    void statsAreClampedToServerLimits() {
        SpawnerLevel l = SpawnerLevel.VANILLA.with(SpawnerLevel.Stat.SPAWN_COUNT, 0);
        assertEquals(SpawnerLevel.Stat.SPAWN_COUNT.min, l.spawnCount());
        SpawnerLevel big = SpawnerLevel.VANILLA.with(SpawnerLevel.Stat.MAX_DELAY, Integer.MAX_VALUE);
        assertEquals(SpawnerLevel.Stat.MAX_DELAY.max, big.maxDelay());
        SpawnerLevel invalid = new SpawnerLevel(1, 500, 100, 0, 0, 0, 0, 0, null).validated();
        assertTrue(invalid.minDelay() <= invalid.maxDelay());
        assertTrue(invalid.maxDelay() >= 1);
        assertEquals(AccessRule.OPEN, invalid.rule());
    }
}
