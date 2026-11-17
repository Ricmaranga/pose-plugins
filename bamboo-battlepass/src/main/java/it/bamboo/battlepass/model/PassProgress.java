package it.bamboo.battlepass.model;

import it.bamboo.core.util.Numbers;

import java.util.EnumMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/** One player's progress on one pass: total XP, bought/granted premium, and claimed levels per lane. */
public final class PassProgress {

    private long xp;
    private boolean premium;
    private final Map<Lane, Set<Integer>> claimed = new EnumMap<>(Lane.class);

    public PassProgress() {
        for (Lane lane : Lane.values()) claimed.put(lane, new TreeSet<>());
    }

    public long xp() {
        return xp;
    }

    public void setXp(long xp) {
        this.xp = Math.max(0, xp);
    }

    /** Adds (or with a negative amount removes) XP; never goes below 0 or overflows. */
    public void addXp(long amount) {
        setXp(amount >= 0 ? Numbers.saturatedAdd(xp, amount) : xp + Math.max(amount, -xp));
    }

    /** Premium granted by purchase or command (the permission is checked separately). */
    public boolean premium() {
        return premium;
    }

    public void setPremium(boolean premium) {
        this.premium = premium;
    }

    public boolean isClaimed(int level, Lane lane) {
        return claimed.get(lane).contains(level);
    }

    /** @return false if it was already claimed. */
    public boolean markClaimed(int level, Lane lane) {
        return claimed.get(lane).add(level);
    }

    public Set<Integer> claimed(Lane lane) {
        return Set.copyOf(claimed.get(lane));
    }

    /** XP and claims back to zero; premium is kept, because it may have been paid for. */
    public void resetProgress() {
        xp = 0;
        for (Set<Integer> s : claimed.values()) s.clear();
    }

    /** Nothing worth saving. */
    public boolean isBlank() {
        if (xp != 0 || premium) return false;
        for (Set<Integer> s : claimed.values()) if (!s.isEmpty()) return false;
        return true;
    }
}
