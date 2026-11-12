package it.bamboo.trophies.storage;

import it.bamboo.core.BambooCore;
import it.bamboo.core.storage.AsyncWriter;
import it.bamboo.trophies.BambooTrophies;
import it.bamboo.trophies.model.PlayerTrophyData;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * One {@code playerdata/<uuid>.yml} per player (the Trophies 2.x format), cached while the player is online.
 * Every change is written in the background right away, so nothing waits for a save on quit or shutdown.
 * Main thread only.
 */
public final class PlayerDataStore {

    private final BambooTrophies plugin;
    private final File folder;
    private final Map<UUID, PlayerTrophyData> cache = new HashMap<>();

    public PlayerDataStore(BambooTrophies plugin) {
        this.plugin = plugin;
        this.folder = new File(plugin.getDataFolder(), "playerdata");
        if (!folder.exists() && !folder.mkdirs()) plugin.getLogger().warning("Could not create " + folder);
    }

    public PlayerTrophyData get(UUID id) {
        return cache.computeIfAbsent(id, this::load);
    }

    private PlayerTrophyData load(UUID id) {
        File f = file(id);
        if (!f.exists()) return new PlayerTrophyData(id);
        YamlConfiguration y = YamlConfiguration.loadConfiguration(f);
        return new PlayerTrophyData(id, new HashSet<>(y.getStringList("unlocked")), new HashSet<>(y.getStringList("placed")));
    }

    /** Writes this player's data in the background. */
    public void save(UUID id) {
        PlayerTrophyData data = cache.get(id);
        if (data != null) BambooCore.get().writer().write(file(id), serialize(data));
    }

    /** Wipes everything a player unlocked and placed. */
    public void purge(UUID id) {
        get(id).clear();
        save(id);
    }

    /** Player quit: forget the cached copy (it was saved on every change). */
    public void unload(UUID id) {
        cache.remove(id);
    }

    /** Shutdown: write everything synchronously, as a last safety net. */
    public void saveAllNow() {
        for (PlayerTrophyData data : cache.values()) {
            AsyncWriter.writeNow(file(data.playerId()), serialize(data), plugin.getLogger());
        }
    }

    private File file(UUID id) {
        return new File(folder, id + ".yml");
    }

    private static String serialize(PlayerTrophyData data) {
        YamlConfiguration y = new YamlConfiguration();
        List<String> unlocked = new ArrayList<>(data.unlocked());
        List<String> placed = new ArrayList<>(data.placed());
        unlocked.sort(null);
        placed.sort(null);
        y.set("unlocked", unlocked);
        y.set("placed", placed);
        return y.saveToString();
    }
}
