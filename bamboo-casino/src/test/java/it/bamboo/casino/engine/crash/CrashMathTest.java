package it.bamboo.casino.engine.crash;

import org.junit.jupiter.api.Test;

import java.util.SplittableRandom;
import java.util.random.RandomGenerator;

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
    void instantCrashIsOneNotAnError() {
        // nextDouble() close to 0 draws u close to 1: the 3% of rounds that crash at 1.00x.
        RandomGenerator almostZero = () -> 0L;
        assertEquals(1.0, CrashMath.crashPoint(0.03, 100, almostZero));
        RandomGenerator nearInstant = new RandomGenerator() {
            @Override
            public long nextLong() {
                return 0;
            }

            @Override
            public double nextDouble() {
                return 0.02;
            }
        };
        assertEquals(1.0, CrashMath.crashPoint(0.03, 100, nearInstant));
    }

    @Test
    void multiplierGrowsFromOne() {
        assertEquals(1.0, CrashMath.multiplierAt(0, 0.07, 0));
        assertTrue(CrashMath.multiplierAt(200, 0.07, 0) > 1.9);
        assertTrue(CrashMath.multiplierAt(201, 0.07, 0) >= CrashMath.multiplierAt(200, 0.07, 0));
    }

    @Test
    void accelerationMakesHighMultipliersClimbFaster() {
        double speed = 0.05, accel = 0.005;
        // Relative growth over one second rises with time (and with the multiplier).
        double early = CrashMath.multiplierAt(40, speed, accel) / CrashMath.multiplierAt(20, speed, accel);
        double late = CrashMath.multiplierAt(620, speed, accel) / CrashMath.multiplierAt(600, speed, accel);
        assertTrue(late > early + 0.05, "late " + late + " vs early " + early);
        // Without acceleration the relative growth per second stays the same.
        double flatEarly = CrashMath.multiplierAt(40, speed, 0) / CrashMath.multiplierAt(20, speed, 0);
        double flatLate = CrashMath.multiplierAt(620, speed, 0) / CrashMath.multiplierAt(600, speed, 0);
        assertEquals(flatEarly, flatLate, 0.01);
    }

    @Test
    void defaultCurveTimings() {
        // The timings quoted in config.yml for speed 0.05, acceleration 0.005.
        assertEquals(9.4, CrashMath.secondsTo(2, 0.05, 0.005), 0.2);
        assertEquals(22, CrashMath.secondsTo(10, 0.05, 0.005), 0.3);
        assertEquals(34, CrashMath.secondsTo(100, 0.05, 0.005), 0.3);
        // secondsTo is the inverse of multiplierAt.
        long ticks = Math.round(CrashMath.secondsTo(10, 0.05, 0.005) * 20);
        assertEquals(10, CrashMath.multiplierAt(ticks, 0.05, 0.005), 0.15);
        assertEquals(Math.log(2) / 0.07, CrashMath.secondsTo(2, 0.07, 0), 1e-9);
    }
}
