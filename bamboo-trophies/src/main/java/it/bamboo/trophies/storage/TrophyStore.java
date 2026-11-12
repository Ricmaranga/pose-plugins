package it.bamboo.trophies.storage;

import it.bamboo.core.config.YamlFile;
import it.bamboo.trophies.BambooTrophies;
import it.bamboo.trophies.model.Trophy;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * All trophies, kept in memory and written to {@code trophies.yml} in the background after every change.
 * Main thread only.
 */
public final class TrophyStore {

    private final BambooTrophies plugin;
    private final YamlFile file;
    private final Map<String, Trophy> trophies = new LinkedHashMap<>();

    public TrophyStore(BambooTrophies plugin) {
        this.plugin = plugin;
        // Not auto-updated: admins delete trophies on purpose, they must never come back.
        this.file = new YamlFile(plugin, "trophies.yml", false);
        load();
    }

    /** Re-reads trophies.yml (on a YAML error the previous trophies stay loaded). */
    public void load() {
        file.reload();
        trophies.clear();
        trophies.putAll(TrophyCodec.read(file.get()));
        plugin.getLogger().info("Loaded " + trophies.size() + " trophies.");
    }

    private void save() {
        TrophyCodec.write(file.get(), trophies.values());
        file.saveAsync();
    }

    /** Exact id first, then case-insensitive (ids typed in commands are often lower-cased). */
    public Trophy get(String id) {
        if (id == null) return null;
        Trophy t = trophies.get(id);
        if (t != null) return t;
        for (Trophy candidate : trophies.values()) if (candidate.id().equalsIgnoreCase(id)) return candidate;
        return null;
    }

    public Collection<Trophy> all() {
        return Collections.unmodifiableCollection(trophies.values());
    }

    public List<Trophy> sortedBySlot() {
        List<Trophy> list = new ArrayList<>(trophies.values());
        list.sort(Comparator.comparingInt(Trophy::slot));
        return list;
    }

    public List<String> ids() {
        return new ArrayList<>(trophies.keySet());
    }

    /** Adds or replaces a trophy and saves. */
    public void put(Trophy trophy) {
        trophies.put(trophy.id(), trophy);
        save();
    }

    /** Saves after a trophy object was edited in place. */
    public void changed(Trophy trophy) {
        if (trophies.get(trophy.id()) == trophy) save();
        else put(trophy);
    }

    public void delete(String id) {
        if (trophies.remove(id) != null) save();
    }

    public Trophy bySlot(int slot) {
        for (Trophy t : trophies.values()) if (t.slot() == slot) return t;
        return null;
    }

    public boolean isSlotTaken(int slot, String exceptId) {
        for (Trophy t : trophies.values()) {
            if (t.slot() == slot && !t.id().equals(exceptId)) return true;
        }
        return false;
    }

    /** @return the first slot below {@code maxSlots} with no trophy, or -1 when the showcase is full. */
    public int firstFreeSlot(int maxSlots) {
        for (int i = 0; i < maxSlots; i++) if (!isSlotTaken(i, null)) return i;
        return -1;
    }
}
