package it.bamboo.core.economy.builtin;

import org.bukkit.entity.Player;

/**
 * Vanilla experience formulas.
 * <p>
 * Why not {@code Player#getTotalExperience()}: that counter is not updated by enchanting or by
 * {@code /xp levels}, so it drifts from what the XP bar shows. We compute the total from level + progress,
 * which is always exact.
 */
public final class ExpMath {

    private ExpMath() {
    }

    /** Points needed to go from {@code level} to {@code level + 1}. */
    public static int toNextLevel(int level) {
        if (level <= 15) return 2 * level + 7;
        if (level <= 30) return 5 * level - 38;
        return 9 * level - 158;
    }

    /** Total points needed to reach {@code level} from 0. */
    public static long totalForLevel(int level) {
        long l = Math.max(0, level);
        if (l <= 16) return l * l + 6 * l;
        if (l <= 31) return Math.round(2.5 * l * l - 40.5 * l + 360);
        return Math.round(4.5 * l * l - 162.5 * l + 2220);
    }

    /** Exact total points the player holds right now. */
    public static long total(Player player) {
        int level = player.getLevel();
        return totalForLevel(level) + Math.round(toNextLevel(level) * (double) player.getExp());
    }

    /** Sets the player's experience to exactly {@code total} points. */
    public static void setTotal(Player player, long total) {
        long t = Math.max(0, Math.min(Integer.MAX_VALUE, total));
        int level = 0;
        // Coarse jump then fine steps: at most a few iterations even for huge totals.
        while (totalForLevel(level + 1024) <= t) level += 1024;
        while (totalForLevel(level + 1) <= t) level++;
        long remainder = t - totalForLevel(level);
        player.setExp(0f);
        player.setLevel(level);
        float progress = (float) remainder / toNextLevel(level);
        player.setExp(Math.max(0f, Math.min(0.9999f, progress)));
        player.setTotalExperience((int) t);
    }
}
