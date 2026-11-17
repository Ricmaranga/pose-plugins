package it.bamboo.battlepass.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class XpCurveTest {

    @Test
    void flatCurveCostsTheSameEveryLevel() {
        XpCurve c = new XpCurve(1000, 0);
        assertEquals(1000, c.required(1));
        assertEquals(1000, c.required(50));
        assertEquals(30_000, c.totalFor(30));
    }

    @Test
    void increasingCurveAddsTheIncreaseOncePerLevel() {
        XpCurve c = new XpCurve(100, 50);
        assertEquals(100, c.required(1));
        assertEquals(150, c.required(2));
        assertEquals(550, c.required(10));
        assertEquals(100 + 150 + 200, c.totalFor(3));
    }

    @Test
    void progressSplitsTotalXpIntoLevelAndRemainder() {
        XpCurve c = new XpCurve(100, 50);
        XpCurve.Progress p = c.progress(320, 10); // 100 + 150 = 250 -> level 2, 70 of 200 towards level 3
        assertEquals(2, p.level());
        assertEquals(70, p.xpInLevel());
        assertEquals(200, p.xpForLevel());
        assertEquals(35, p.percent());
        assertFalse(p.maxed());
    }

    @Test
    void exactlyEnoughXpReachesTheLevel() {
        XpCurve c = new XpCurve(1000, 0);
        assertEquals(0, c.levelFor(999, 30));
        assertEquals(1, c.levelFor(1000, 30));
        assertEquals(0, c.levelFor(0, 30));
        assertEquals(0, c.levelFor(-5, 30));
    }

    @Test
    void levelIsCappedAtTheLastLevel() {
        XpCurve c = new XpCurve(1000, 0);
        XpCurve.Progress p = c.progress(1_000_000, 30);
        assertEquals(30, p.level());
        assertTrue(p.maxed());
        assertEquals(100, p.percent());
    }

    @Test
    void hugeValuesSaturateInsteadOfOverflowing() {
        XpCurve c = new XpCurve(Long.MAX_VALUE / 2, Long.MAX_VALUE / 2);
        assertEquals(Long.MAX_VALUE, c.totalFor(1000));
        assertEquals(0, c.levelFor(Long.MAX_VALUE / 4, 1000));
    }

    @Test
    void invalidSettingsAreClamped() {
        XpCurve c = new XpCurve(0, -10);
        assertEquals(1, c.perLevel());
        assertEquals(0, c.increasePerLevel());
    }
}
