package it.bamboo.casino.engine.crash;

import java.util.random.RandomGenerator;

/**
 * Crash maths. The crash point is drawn so that, for any cash-out target {@code x}, the chance of reaching it is
 * {@code (1 - edge) / x}: every strategy returns {@code 1 - edge} on average. A share {@code edge} of rounds crash
 * instantly at 1.00x. How fast the multiplier climbs never changes the odds, only how long a round lasts.
 */
public final class CrashMath {

    private CrashMath() {
    }

    /** Crash point with two decimals, at least 1.00 and at most {@code max}. */
    public static double crashPoint(double houseEdge, double max, RandomGenerator rng) {
        double edge = Math.max(0, Math.min(0.99, houseEdge));
        double u = 1 - rng.nextDouble(); // (0, 1]
        double c = Math.floor(100 * (1 - edge) / u) / 100;
        // Not Math.clamp(max, 1.01, c): that throws whenever c < 1.01, which is every instant crash.
        return Math.min(Math.max(1, c), Math.max(1.01, max));
    }

    /**
     * Multiplier after {@code ticks} of flight, floored to two decimals: {@code e^(speed·t + acceleration·t²/2)} with
     * {@code t} in seconds. The growth rate starts at {@code speed} per second and rises by {@code acceleration} every
     * second, so the higher the multiplier, the faster it climbs. With {@code acceleration} 0 it grows steadily.
     */
    public static double multiplierAt(long ticks, double speed, double acceleration) {
        double t = Math.max(0, ticks) / 20.0;
        double m = Math.exp(Math.max(0, speed) * t + Math.max(0, acceleration) * t * t / 2);
        return Math.floor(m * 100 + 1e-9) / 100;
    }

    /** Seconds of flight until the multiplier reaches {@code multiplier} (the inverse of {@link #multiplierAt}). */
    public static double secondsTo(double multiplier, double speed, double acceleration) {
        double target = Math.log(Math.max(1, multiplier));
        double s = Math.max(0, speed), a = Math.max(0, acceleration);
        if (a <= 0) return s <= 0 ? Double.POSITIVE_INFINITY : target / s;
        // a/2·t² + s·t − target = 0
        return (-s + Math.sqrt(s * s + 2 * a * target)) / a;
    }
}
