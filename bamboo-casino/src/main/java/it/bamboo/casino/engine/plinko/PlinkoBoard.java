package it.bamboo.casino.engine.plinko;

import java.util.ArrayList;
import java.util.List;
import java.util.random.RandomGenerator;

/**
 * A Plinko board with {@link #BINS} bins. The bin is drawn from the weights first; the ball's path down the pegs is
 * then built to end there, so the odds are exactly what the admin configured and the fall still looks random.
 */
public final class PlinkoBoard {

    public static final int BINS = 9;
    public static final int START = BINS / 2;

    private final String id;
    private final String name;
    private final double[] multipliers;
    private final double[] weights;
    private final double totalWeight;

    public PlinkoBoard(String id, String name, double[] multipliers, double[] weights) {
        if (multipliers.length != BINS || weights.length != BINS)
            throw new IllegalArgumentException("a board needs exactly " + BINS + " multipliers and " + BINS + " weights");
        double total = 0;
        for (double w : weights) {
            if (w < 0 || !Double.isFinite(w)) throw new IllegalArgumentException("weights can't be negative");
            total += w;
        }
        if (total <= 0) throw new IllegalArgumentException("at least one weight must be above 0");
        for (double m : multipliers) if (m < 0 || !Double.isFinite(m)) throw new IllegalArgumentException("multipliers can't be negative");
        this.id = id;
        this.name = name;
        this.multipliers = multipliers.clone();
        this.weights = weights.clone();
        this.totalWeight = total;
    }

    public int drop(RandomGenerator rng) {
        double roll = rng.nextDouble() * totalWeight;
        for (int i = 0; i < BINS; i++) {
            roll -= weights[i];
            if (roll < 0) return i;
        }
        for (int i = BINS - 1; i >= 0; i--) if (weights[i] > 0) return i;
        return START;
    }

    /**
     * Columns the ball visits on each of {@code steps} rows below the start, ending in {@code target}. Each step moves
     * at most one column; sideways moves are preferred so the ball bounces instead of sliding straight down.
     */
    public static int[] path(int target, int steps, RandomGenerator rng) {
        if (Math.abs(target - START) > steps) throw new IllegalArgumentException("target out of reach");
        int[] cols = new int[steps];
        int pos = START;
        for (int i = 0; i < steps; i++) {
            int left = steps - i - 1;
            List<Integer> moves = new ArrayList<>(5);
            for (int m = -1; m <= 1; m++) {
                int next = pos + m;
                if (next < 0 || next >= BINS || Math.abs(target - next) > left) continue;
                moves.add(m);
                if (m != 0) moves.add(m); // sideways twice as likely
            }
            pos += moves.get(rng.nextInt(moves.size()));
            cols[i] = pos;
        }
        return cols;
    }

    public double rtp() {
        double sum = 0;
        for (int i = 0; i < BINS; i++) sum += weights[i] * multipliers[i];
        return sum / totalWeight;
    }

    public double chance(int bin) {
        return weights[bin] / totalWeight;
    }

    public String id() {
        return id;
    }

    public String name() {
        return name;
    }

    public double multiplier(int bin) {
        return multipliers[bin];
    }

    public double maxMultiplier() {
        double max = 0;
        for (double m : multipliers) max = Math.max(max, m);
        return max;
    }
}
