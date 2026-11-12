package it.bamboo.spawners.service;

import it.bamboo.spawners.model.UnlockIds;
import it.bamboo.spawners.model.UnlockScope;
import it.bamboo.spawners.storage.SpawnerRepository;

import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Player unlocks granted with {@code /spawners unlock} (typically run from the console by a store such as Tebex).
 * <p>
 * Each (player, unlock id) has a permanent flag and a credit counter:
 * a {@link UnlockScope#PLAYER} grant sets the flag, a {@link UnlockScope#CREDIT} grant adds credits that are
 * consumed one by one. All changes are saved immediately (unlocks are usually bought with real money).
 */
public final class UnlockService {

    public record Entry(boolean permanent, int credits) {
        public boolean active() {
            return permanent || credits > 0;
        }
    }

    private final SpawnerRepository repository;
    private final Map<UUID, Map<String, Entry>> data = new HashMap<>();

    public UnlockService(SpawnerRepository repository) {
        this.repository = repository;
    }

    public void load(List<SpawnerRepository.UnlockRow> rows) {
        data.clear();
        for (SpawnerRepository.UnlockRow r : rows) {
            data.computeIfAbsent(r.player(), k -> new LinkedHashMap<>())
                    .put(UnlockIds.normalize(r.unlock()), new Entry(r.permanent(), Math.max(0, r.credits())));
        }
    }

    public Entry get(UUID player, String id) {
        Map<String, Entry> m = data.get(player);
        Entry e = m == null ? null : m.get(UnlockIds.normalize(id));
        return e == null ? new Entry(false, 0) : e;
    }

    public boolean has(UUID player, String id) {
        return get(player, id).active();
    }

    public Map<String, Entry> of(UUID player) {
        Map<String, Entry> m = data.get(player);
        return m == null ? Map.of() : Collections.unmodifiableMap(m);
    }

    /** PLAYER scope: permanent. CREDIT scope: {@code amount} more credits. */
    public Entry grant(UUID player, String id, UnlockScope scope, int amount) {
        String key = UnlockIds.normalize(id);
        Entry old = get(player, key);
        Entry updated = scope == UnlockScope.PLAYER
                ? new Entry(true, old.credits())
                : new Entry(old.permanent(), (int) Math.min(Integer.MAX_VALUE, (long) old.credits() + Math.max(1, amount)));
        put(player, key, updated);
        return updated;
    }

    /** Removes the unlock completely (permanent flag and all credits). Already-upgraded spawners keep their upgrade. */
    public boolean revoke(UUID player, String id) {
        String key = UnlockIds.normalize(id);
        if (!get(player, key).active()) return false;
        put(player, key, new Entry(false, 0));
        return true;
    }

    /** Consumes {@code n} credits; a permanent unlock never consumes. @return false if not enough credits. */
    public boolean consume(UUID player, String id, int n) {
        String key = UnlockIds.normalize(id);
        Entry e = get(player, key);
        if (e.permanent()) return true;
        if (e.credits() < n) return false;
        put(player, key, new Entry(false, e.credits() - n));
        return true;
    }

    /** Gives back credits consumed by a purchase that failed afterwards. */
    public void restore(UUID player, String id, int n) {
        String key = UnlockIds.normalize(id);
        Entry e = get(player, key);
        if (e.permanent()) return;
        put(player, key, new Entry(false, e.credits() + n));
    }

    private void put(UUID player, String key, Entry e) {
        Map<String, Entry> m = data.computeIfAbsent(player, k -> new LinkedHashMap<>());
        if (e.active()) m.put(key, e);
        else {
            m.remove(key);
            if (m.isEmpty()) data.remove(player);
        }
        repository.writeUnlock(player, key, e.permanent(), e.credits());
    }
}
