package it.bamboo.casino.engine.crash;

import java.util.random.RandomGenerator;

/**
 * Crash maths. The crash point is drawn so that, for any cash-out target {@code x}, the chance of reaching it is
 * {@code (1 - edge) / x}: every strategy returns {@code 1 - edge} on average. A share {@code edge} of rounds crash
 * instantly at 1.00x.
 */
public final class CrashMath {

    private CrashMath() {
    }

    /** Crash point with two decimals, at least 1.00 and at most {@code max}. */
    public static double crashPoint(double houseEdge, double max, RandomGenerator rng) {
        double edge = Math.max(0, Math.min(0.99, houseEdge));
        double u = 1 - rng.nextDouble(); // (0, 1]
        double c = Math.floor(100 * (1 - edge) / u) / 100;
        if (c < 1) c = 1;
        return Math.min(c, Math.max(1.01, max));
    }

    /** Multiplier shown after {@code ticks} of flight, floored to two decimals. */
    public static double multiplierAt(long ticks, double speedPerSecond) {
        double m = Math.exp(Math.max(0, speedPerSecond) * ticks / 20.0);
        return Math.floor(m * 100 + 1e-9) / 100;
    }
}
