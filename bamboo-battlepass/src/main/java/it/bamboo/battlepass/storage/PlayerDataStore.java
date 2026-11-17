package it.bamboo.battlepass.storage;

import it.bamboo.battlepass.BambooBattlepass;
import it.bamboo.battlepass.model.Lane;
import it.bamboo.battlepass.model.PassProgress;
import it.bamboo.battlepass.model.PlayerData;
import it.bamboo.core.BambooCore;
import it.bamboo.core.storage.AsyncWriter;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * One {@code playerdata/<uuid>.yml} per player, cached while the player is online.
 * Every change is written in the background right away (like bbTrophies), so a crash loses nothing that was claimed.
 * Main thread only.
 * <pre>
 * passes:
 *   season-1:
 *     xp: 12500
 *     premium: true
 *     claimed-free: [1, 2, 3]
 *     claimed-premium: [1, 2]
 * </pre>
 */
public final class PlayerDataStore {

    private final BambooBattlepass plugin;
    private final File folder;
    /** A cached copy is kept at least this long after its last write, so a reload never reads an older file. */
    private static final long KEEP_AFTER_WRITE_MS = 10_000;
    private static final long RELEASE_CHECK_TICKS = 200L;

    private final Map<UUID, PlayerData> cache = new HashMap<>();
    private final Map<UUID, Long> lastWrite = new HashMap<>();

    public PlayerDataStore(BambooBattlepass plugin) {
        this.plugin = plugin;
        this.folder = new File(plugin.getDataFolder(), "playerdata");
        if (!folder.exists() && !folder.mkdirs()) plugin.getLogger().warning("Could not create " + folder);
    }

    public PlayerData get(UUID id) {
        return cache.computeIfAbsent(id, this::load);
    }

    private PlayerData load(UUID id) {
        File f = file(id);
        if (!f.exists()) return new PlayerData(id);
        return parse(id, YamlConfiguration.loadConfiguration(f));
    }

    /** Writes this player's data in the background. */
    public void save(UUID id) {
        PlayerData data = cache.get(id);
        if (data == null) return;
        BambooCore.get().writer().write(file(id), serialize(data));
        lastWrite.put(id, System.currentTimeMillis());
    }

    /**
     * Changes a player's data whether they are online or not (commands from the console or a store) and saves it.
     * An offline player's copy is released later (see {@link #release}).
     */
    public void edit(UUID id, Consumer<PlayerData> change) {
        PlayerData data = get(id);
        change.accept(data);
        save(id);
        if (Bukkit.getPlayer(id) == null) release(id);
    }

    /**
     * Forgets an offline player's cached copy once its last background write has surely finished.
     * Dropping it at once would be unsafe: two quick store commands for an offline player could re-read the file
     * before the first write landed, and the second change would overwrite the first.
     */
    public void release(UUID id) {
        plugin.tasks().later(() -> {
            if (Bukkit.getPlayer(id) != null || !cache.containsKey(id)) return;
            Long written = lastWrite.get(id);
            if (written != null && System.currentTimeMillis() - written < KEEP_AFTER_WRITE_MS) {
                release(id);
                return;
            }
            cache.remove(id);
            lastWrite.remove(id);
        }, RELEASE_CHECK_TICKS);
    }

    /** Shutdown: write everything synchronously, as a last safety net. */
    public void saveAllNow() {
        for (PlayerData data : cache.values()) {
            AsyncWriter.writeNow(file(data.playerId()), serialize(data), plugin.getLogger());
        }
    }

    private File file(UUID id) {
        return new File(folder, id + ".yml");
    }

    // ------------------------------------------------------------------ format (static for tests)

    static PlayerData parse(UUID id, ConfigurationSection y) {
        PlayerData data = new PlayerData(id);
        ConfigurationSection passes = y.getConfigurationSection("passes");
        if (passes == null) return data;
        for (String passId : passes.getKeys(false)) {
            ConfigurationSection s = passes.getConfigurationSection(passId);
            if (s == null) continue;
            PassProgress p = new PassProgress();
            p.setXp(s.getLong("xp", 0));
            p.setPremium(s.getBoolean("premium", false));
            for (Lane lane : Lane.values()) {
                for (Integer level : s.getIntegerList("claimed-" + lane.key())) p.markClaimed(level, lane);
            }
            data.put(passId, p);
        }
        return data;
    }

    static String serialize(PlayerData data) {
        YamlConfiguration y = new YamlConfiguration();
        for (Map.Entry<String, PassProgress> e : data.all().entrySet()) {
            PassProgress p = e.getValue();
            if (p.isBlank()) continue;
            String base = "passes." + e.getKey();
            y.set(base + ".xp", p.xp());
            y.set(base + ".premium", p.premium());
            for (Lane lane : Lane.values()) y.set(base + ".claimed-" + lane.key(), p.claimed(lane).stream().sorted().toList());
        }
        return y.saveToString();
    }
}
