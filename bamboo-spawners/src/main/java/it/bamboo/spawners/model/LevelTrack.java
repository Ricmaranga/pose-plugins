package it.bamboo.spawners.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * An ordered list of levels (1..N). The admin decides N: levels can be added and removed in game.
 * <p>
 * There is always a {@code default} track; per-mob tracks (e.g. {@code BLAZE}) override it for that mob.
 * Spawners whose stored level is above the current maximum are treated as max level (their data is not
 * changed, so re-adding the level restores them).
 */
public final class LevelTrack {

    public static final String DEFAULT_ID = "default";
    public static final int MAX_LEVELS = 500;

    private final String id;
    private final List<SpawnerLevel> levels;

    public LevelTrack(String id, List<SpawnerLevel> levels) {
        this.id = id;
        this.levels = new ArrayList<>();
        int n = 1;
        for (SpawnerLevel l : levels) {
            if (n > MAX_LEVELS) break;
            this.levels.add(l.withLevel(n++).validated());
        }
        if (this.levels.isEmpty()) this.levels.add(SpawnerLevel.VANILLA);
    }

    public String id() {
        return id;
    }

    public boolean isDefault() {
        return DEFAULT_ID.equals(id);
    }

    public int maxLevel() {
        return levels.size();
    }

    /** Level stats, clamped to 1..max. */
    public SpawnerLevel get(int level) {
        int idx = Math.max(1, Math.min(levels.size(), level)) - 1;
        return levels.get(idx);
    }

    /** @return the level after {@code level}, or null at max. */
    public SpawnerLevel next(int level) {
        int current = Math.max(1, Math.min(levels.size(), level));
        return current >= levels.size() ? null : levels.get(current);
    }

    public List<SpawnerLevel> levels() {
        return Collections.unmodifiableList(levels);
    }

    public void set(SpawnerLevel level) {
        int idx = level.level() - 1;
        if (idx >= 0 && idx < levels.size()) levels.set(idx, level.validated());
    }

    /** Appends a copy of the last level (same stats and rule) as the new top level. */
    public SpawnerLevel addLevel() {
        if (levels.size() >= MAX_LEVELS) return null;
        SpawnerLevel last = levels.get(levels.size() - 1);
        AccessRule rule = last.level() == 1 ? AccessRule.OPEN : last.rule();
        SpawnerLevel added = last.withLevel(levels.size() + 1).withRule(rule);
        levels.add(added);
        return added;
    }

    /** Removes the top level; a track always keeps level 1. */
    public boolean removeLast() {
        if (levels.size() <= 1) return false;
        levels.remove(levels.size() - 1);
        return true;
    }

    public LevelTrack copy(String newId) {
        return new LevelTrack(newId, levels);
    }
}
