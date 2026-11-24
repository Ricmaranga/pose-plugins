package it.bamboo.core.storage;

import it.bamboo.core.BambooCore;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * One {@code <folder>/<uuid>.yml} per player, cached while it is in use. Main thread only.
 * <ul>
 *     <li>Every change is written in the background right away ({@link #save}), so nothing waits for a save on quit or
 *     shutdown and a crash loses nothing. {@link #saveAllNow()} on disable is only a last safety net.</li>
 *     <li>Works for offline players too ({@link #edit}: commands from the console or a store).</li>
 *     <li>A cached copy is forgotten ({@link #release}) only once its last background write has surely landed.
 *     Dropping it at once would be unsafe: a quick rejoin, or two quick store commands for an offline player,
 *     could re-read the file before the write finished, and the next change would overwrite the previous one.</li>
 * </ul>
 *
 * @param <T> the per-player data
 */
public abstract class PlayerFiles<T> {

    /** A cached copy is kept at least this long after its last write. */
    private static final long KEEP_AFTER_WRITE_MS = 10_000;
    private static final long RELEASE_CHECK_TICKS = 200L;

    protected final Plugin plugin;
    private final File folder;
    private final Map<UUID, T> cache = new HashMap<>();
    private final Map<UUID, Long> lastWrite = new HashMap<>();

    /** @param folderName folder inside the plugin's data folder, e.g. {@code playerdata} */
    protected PlayerFiles(Plugin plugin, String folderName) {
        this.plugin = plugin;
        this.folder = new File(plugin.getDataFolder(), folderName);
        if (!folder.exists() && !folder.mkdirs()) plugin.getLogger().warning("Could not create " + folder);
    }

    /** Data of a player without a file yet. */
    protected abstract T create(UUID id);

    /** Reads a player's file. */
    protected abstract T read(UUID id, YamlConfiguration yaml);

    /** The YAML text to save for {@code data}. */
    protected abstract String write(T data);

    /** The player's data, loaded from disk the first time. */
    public T get(UUID id) {
        return cache.computeIfAbsent(id, this::load);
    }

    private T load(UUID id) {
        File f = file(id);
        if (!f.exists()) return create(id);
        return read(id, YamlConfiguration.loadConfiguration(f));
    }

    /** Writes this player's data in the background. */
    public void save(UUID id) {
        T data = cache.get(id);
        if (data == null) return;
        BambooCore.get().writer().write(file(id), write(data));
        lastWrite.put(id, System.currentTimeMillis());
    }

    /**
     * Changes a player's data whether they are online or not, and saves it.
     * An offline player's copy is released afterwards (see {@link #release}).
     */
    public void edit(UUID id, Consumer<T> change) {
        T data = get(id);
        change.accept(data);
        save(id);
        if (Bukkit.getPlayer(id) == null) release(id);
    }

    /** Forgets the cached copy of a player who is offline, once its last background write has surely finished. */
    public void release(UUID id) {
        if (!plugin.isEnabled()) return;
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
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

    /** Shutdown: writes every cached player synchronously. */
    public void saveAllNow() {
        for (Map.Entry<UUID, T> e : cache.entrySet()) {
            AsyncWriter.writeNow(file(e.getKey()), write(e.getValue()), plugin.getLogger());
        }
    }

    protected File file(UUID id) {
        return new File(folder, id + ".yml");
    }
}
