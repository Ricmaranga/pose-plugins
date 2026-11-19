package it.bamboo.casino.engine.crash;

import org.junit.jupiter.api.Test;

import java.util.SplittableRandom;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CrashMathTest {

    @Test
    void everyCashOutTargetReturnsOneMinusTheEdge() {
        SplittableRandom rng = new SplittableRandom(11);
        int n = 400_000;
        double[] targets = {1.01, 1.5, 2, 5, 10};
        double[] paid = new double[targets.length];
        for (int i = 0; i < n; i++) {
            double c = CrashMath.crashPoint(0.03, 1000, rng);
            for (int t = 0; t < targets.length; t++) if (c >= targets[t]) paid[t] += targets[t];
        }
        for (int t = 0; t < targets.length; t++) {
            assertEquals(0.97, paid[t] / n, targets[t] >= 5 ? 0.03 : 0.01, "target " + targets[t]);
        }
    }

    @Test
    void crashPointIsCappedAndNeverBelowOne() {
        SplittableRandom rng = new SplittableRandom(5);
        for (int i = 0; i < 100_000; i++) {
            double c = CrashMath.crashPoint(0.03, 50, rng);
            assertTrue(c >= 1 && c <= 50);
        }
    }

    @Test
    void multiplierGrowsFromOne() {
        assertEquals(1.0, CrashMath.multiplierAt(0, 0.07));
        assertTrue(CrashMath.multiplierAt(200, 0.07) > 1.9);
        assertTrue(CrashMath.multiplierAt(201, 0.07) >= CrashMath.multiplierAt(200, 0.07));
    }
}
