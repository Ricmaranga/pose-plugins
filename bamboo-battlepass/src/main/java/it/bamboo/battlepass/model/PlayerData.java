package it.bamboo.battlepass.model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** Everything stored for one player: progress per pass id. */
public final class PlayerData {

    private final UUID playerId;
    private final Map<String, PassProgress> passes = new LinkedHashMap<>();

    public PlayerData(UUID playerId) {
        this.playerId = playerId;
    }

    public UUID playerId() {
        return playerId;
    }

    /** Progress on a pass, created empty on first use. */
    public PassProgress progress(String passId) {
        return passes.computeIfAbsent(passId, id -> new PassProgress());
    }

    public void put(String passId, PassProgress progress) {
        passes.put(passId, progress);
    }

    public Map<String, PassProgress> all() {
        return Collections.unmodifiableMap(passes);
    }
}
