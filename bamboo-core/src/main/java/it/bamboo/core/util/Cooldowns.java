package it.bamboo.core.util;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Per-player cooldowns. Entries expire lazily, so the map never needs a cleanup task. */
public final class Cooldowns {

    private final Map<UUID, Long> until = new ConcurrentHashMap<>();

    /**
     * @return true and starts the cooldown if the player is not on cooldown; false otherwise.
     */
    public boolean tryUse(UUID player, long millis) {
        long now = System.currentTimeMillis();
        Long end = until.get(player);
        if (end != null && end > now) return false;
        until.put(player, now + millis);
        return true;
    }

    public long remainingMillis(UUID player) {
        Long end = until.get(player);
        return end == null ? 0 : Math.max(0, end - System.currentTimeMillis());
    }

    public void clear(UUID player) {
        until.remove(player);
    }
}
