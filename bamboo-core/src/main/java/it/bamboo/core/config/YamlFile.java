package it.bamboo.core.config;

import it.bamboo.core.BambooCore;
import it.bamboo.core.storage.AsyncWriter;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.logging.Level;

/**
 * A YAML file in the plugin's data folder with create-from-jar, optional auto-update, and async saving.
 * <p>
 * {@link #saveAsync()} serialises on the calling (main) thread, so the file always matches the in-memory
 * state at that moment, and only the disk I/O happens on BambooCore's writer thread.
 */
public final class YamlFile {

    private final JavaPlugin plugin;
    private final String name;
    private final File file;
    private final boolean autoUpdate;
    private final String[] ignoredPrefixes;
    private YamlConfiguration yaml = new YamlConfiguration();

    /**
     * @param autoUpdate      true for settings files (adds new default keys); false for data-like files
     *                        (shop entries, levels) where admins delete entries on purpose
     * @param ignoredPrefixes see {@link ConfigUpdater#update(JavaPlugin, String, String...)}
     */
    public YamlFile(JavaPlugin plugin, String name, boolean autoUpdate, String... ignoredPrefixes) {
        this.plugin = plugin;
        this.name = name;
        this.file = new File(plugin.getDataFolder(), name);
        this.autoUpdate = autoUpdate;
        this.ignoredPrefixes = ignoredPrefixes;
        reload();
    }

    /** Re-reads the file from disk. On a YAML error the previous content is kept and the error is logged. */
    public void reload() {
        if (!file.exists()) {
            if (plugin.getResource(name) != null) plugin.saveResource(name, false);
        } else if (autoUpdate) {
            ConfigUpdater.update(plugin, name, ignoredPrefixes);
        }
        if (!file.exists()) {
            yaml = new YamlConfiguration();
            return;
        }
        YamlConfiguration fresh = new YamlConfiguration();
        try {
            fresh.load(file);
            yaml = fresh;
        } catch (Exception e) {
            plugin.getLogger().log(Level.SEVERE, name + " could not be loaded (YAML error). Keeping the previous version in memory.", e);
        }
    }

    public YamlConfiguration get() {
        return yaml;
    }

    public File file() {
        return file;
    }

    public String name() {
        return name;
    }

    /** Snapshot now, write in the background. Falls back to a synchronous write if BambooCore is unavailable. */
    public void saveAsync() {
        String snapshot = yaml.saveToString();
        BambooCore core = BambooCore.getOrNull();
        if (core != null && core.isEnabled()) {
            core.writer().write(file, snapshot);
        } else {
            AsyncWriter.writeNow(file, snapshot, plugin.getLogger());
        }
    }

    /** Writes synchronously. Use in {@code onDisable}. */
    public void saveNow() {
        AsyncWriter.writeNow(file, yaml.saveToString(), plugin.getLogger());
    }
}
