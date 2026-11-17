package it.bamboo.battlepass.model;

import it.bamboo.core.util.Numbers;

/**
 * How much XP each level costs: level 1 needs {@code perLevel}, every following level needs
 * {@code increasePerLevel} more than the one before. {@code increasePerLevel = 0} is a flat curve.
 * <p>
 * Players start at level 0 with 0 XP. Progress is stored as one total XP number, so changing the curve never
 * loses anything: levels are recomputed from the total.
 */
public record XpCurve(long perLevel, long increasePerLevel) {

    public XpCurve {
        perLevel = Math.max(1, perLevel);
        increasePerLevel = Math.max(0, increasePerLevel);
    }

    /** XP needed to go from {@code level - 1} to {@code level} ({@code level >= 1}). */
    public long required(int level) {
        return Numbers.saturatedAdd(perLevel, Numbers.saturatedMultiply(increasePerLevel, Math.max(0, level - 1)));
    }

    /** Total XP needed to reach {@code level} from 0. */
    public long totalFor(int level) {
        long sum = 0;
        for (int i = 1; i <= level; i++) sum = Numbers.saturatedAdd(sum, required(i));
        return sum;
    }

    /** Where {@code xp} total XP puts a player on a pass with {@code maxLevel} levels. */
    public Progress progress(long xp, int maxLevel) {
        long left = Math.max(0, xp);
        int level = 0;
        while (level < maxLevel) {
            long need = required(level + 1);
            if (left < need) return new Progress(level, left, need, false);
            left -= need;
            level++;
        }
        return new Progress(level, 0, 0, true);
    }

    public int levelFor(long xp, int maxLevel) {
        return progress(xp, maxLevel).level();
    }

    /**
     * @param level      levels completed (0 = none)
     * @param xpInLevel  XP earned towards the next level
     * @param xpForLevel XP the next level needs in total (0 once maxed)
     * @param maxed      every level of the pass is reached
     */
    public record Progress(int level, long xpInLevel, long xpForLevel, boolean maxed) {

        /** 0-100, rounded down; 100 once maxed. */
        public int percent() {
            if (maxed || xpForLevel <= 0) return 100;
            return (int) Math.min(100, xpInLevel * 100 / xpForLevel);
        }
    }
}
