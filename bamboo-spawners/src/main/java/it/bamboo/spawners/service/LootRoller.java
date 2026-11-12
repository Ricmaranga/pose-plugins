package it.bamboo.spawners.service;

import it.bamboo.spawners.model.LootTable;
import org.bukkit.Material;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.random.RandomGenerator;

/**
 * Rolls loot for N mobs at once.
 * <p>
 * Up to {@link #EXACT_LIMIT} mobs every mob is rolled individually (exactly like N kills). Above that, a normal
 * approximation of the same distribution is used, so a 64-stack never costs thousands of random calls.
 * The mean is exact in both paths; only the spread is approximated, which players cannot tell apart.
 */
public final class LootRoller {

    static final int EXACT_LIMIT = 256;

    private LootRoller() {
    }

    public static Map<Material, Long> roll(LootTable table, long mobs, RandomGenerator rnd) {
        Map<Material, Long> out = new LinkedHashMap<>();
        if (mobs <= 0) return out;
        for (LootTable.Drop d : table.drops()) {
            long amount = mobs <= EXACT_LIMIT ? exact(d, (int) mobs, rnd) : approximate(d, mobs, rnd);
            if (amount > 0) out.put(d.material(), out.getOrDefault(d.material(), 0L) + amount);
        }
        return out;
    }

    public static long rollXp(LootTable table, long mobs, RandomGenerator rnd) {
        if (mobs <= 0 || table.xpMax() <= 0) return 0;
        int lo = table.xpMin(), hi = table.xpMax();
        if (lo == hi) return lo * mobs;
        if (mobs <= EXACT_LIMIT) {
            long total = 0;
            for (int i = 0; i < mobs; i++) total += lo + rnd.nextInt(hi - lo + 1);
            return total;
        }
        double mean = (lo + hi) / 2.0;
        double var = ((hi - lo + 1.0) * (hi - lo + 1.0) - 1) / 12.0;
        return clamp(Math.round(mobs * mean + rnd.nextGaussian() * Math.sqrt(mobs * var)), lo * mobs, hi * mobs);
    }

    private static long exact(LootTable.Drop d, int mobs, RandomGenerator rnd) {
        double p = d.chance() / 100.0;
        int span = d.max() - d.min() + 1;
        long total = 0;
        for (int i = 0; i < mobs; i++) {
            if (p >= 1.0 || rnd.nextDouble() < p) total += d.min() + (span > 1 ? rnd.nextInt(span) : 0);
        }
        return total;
    }

    private static long approximate(LootTable.Drop d, long mobs, RandomGenerator rnd) {
        double p = d.chance() / 100.0;
        long hits;
        if (p >= 1.0) {
            hits = mobs;
        } else if (p <= 0) {
            return 0;
        } else {
            double mean = mobs * p;
            double sd = Math.sqrt(mobs * p * (1 - p));
            hits = clamp(Math.round(mean + rnd.nextGaussian() * sd), 0, mobs);
        }
        if (hits == 0) return 0;
        double avg = (d.min() + d.max()) / 2.0;
        double var = ((d.max() - d.min() + 1.0) * (d.max() - d.min() + 1.0) - 1) / 12.0;
        long total = Math.round(hits * avg + rnd.nextGaussian() * Math.sqrt(hits * var));
        return clamp(total, hits * d.min(), hits * d.max());
    }

    private static long clamp(long v, long lo, long hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
