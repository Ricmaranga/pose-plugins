package it.bamboo.trophies.model;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** Which trophies one player has unlocked and which ones they placed in their showcase. */
public final class PlayerTrophyData {

    private final UUID playerId;
    private final Set<String> unlocked;
    private final Set<String> placed;

    public PlayerTrophyData(UUID playerId) {
        this(playerId, Set.of(), Set.of());
    }

    public PlayerTrophyData(UUID playerId, Set<String> unlocked, Set<String> placed) {
        this.playerId = playerId;
        this.unlocked = new HashSet<>(unlocked);
        this.placed = new HashSet<>(placed);
    }

    public UUID playerId() {
        return playerId;
    }

    public boolean isUnlocked(String trophyId) {
        return unlocked.contains(trophyId);
    }

    /** @return true if it was not unlocked before. */
    public boolean unlock(String trophyId) {
        return unlocked.add(trophyId);
    }

    public Set<String> unlocked() {
        return Set.copyOf(unlocked);
    }

    public boolean isPlaced(String trophyId) {
        return placed.contains(trophyId);
    }

    /** @return true if it was not placed before. */
    public boolean place(String trophyId) {
        return placed.add(trophyId);
    }

    public Set<String> placed() {
        return Set.copyOf(placed);
    }

    public void clear() {
        unlocked.clear();
        placed.clear();
    }
}
