package it.bamboo.core.plugin;

import it.bamboo.core.BambooCore;
import it.bamboo.core.config.ConfigUpdater;
import it.bamboo.core.config.FileWatcher;
import it.bamboo.core.gui.GuiConfig;
import it.bamboo.core.scheduler.Tasks;
import it.bamboo.core.text.Messages;
import it.bamboo.core.update.UpdateChecker;
import org.bstats.bukkit.Metrics;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;

/**
 * Base class for every Bamboo plugin.
 * <p>
 * Handles what used to be copy-pasted in each plugin: core presence and API-version check, messages file,
 * bStats, update check, safe enable (an exception disables the plugin cleanly instead of leaving it half-loaded),
 * and closing the plugin's GUIs on disable.
 * <p>
 * Subclasses implement {@link #onBambooEnable()} / {@link #onBambooDisable()} instead of onEnable/onDisable.
 * plugin.yml must contain {@code depend: [bbCore]}. The plugin's files are in {@code plugins/bbPlugins/<name>/}
 * ({@link PluginFolders}).
 */
public abstract class BambooPlugin extends JavaPlugin {

    /** How often edited .yml files are looked for; an edit is loaded on the check after it is first seen. */
    private static final long AUTO_RELOAD_CHECK_TICKS = 40L;

    private Messages messages;
    private GuiConfig gui;
    private Tasks tasks;
    /** Our bStats, shut down on disable ({@link #stopMetrics}). */
    private Metrics metrics;
    private FileWatcher fileWatcher;
    private boolean started;
    /** For bbCore's {@link StartupMessage}: how long onEnable took, and why the plugin didn't start (null if it did). */
    long enableNanos;
    String startFailure;

    public BambooPlugin() {
        // Before anything reads a file: every Bamboo plugin keeps its folder inside plugins/bbPlugins/.
        PluginFolders.relocate(this);
    }

    /** Core API version this plugin was written against. Bump it when you start using newer core APIs. */
    protected int requiredCoreApi() {
        return 1;
    }

    /** bStats plugin id, or 0 to disable metrics. */
    protected int bStatsId() {
        return 0;
    }

    /** SpigotMC resource id for update checks, or 0 to disable. */
    protected int spigotResourceId() {
        return 0;
    }

    /** Name of the messages file in the jar (null if the plugin has none). */
    protected String messagesFile() {
        return "messages.yml";
    }

    /** Name of the menus file in the jar ({@link #gui()}); without one the menus use their built-in defaults. */
    protected String guiFile() {
        return "gui.yml";
    }

    /** config.yml sections whose entries admins add/remove themselves; see {@link ConfigUpdater}. */
    protected String[] configIgnoredPrefixes() {
        return new String[0];
    }

    /** Permission of the admins told about automatic reloads ({@link #notifyAdmins}); null for nobody. */
    protected String adminPermission() {
        return null;
    }

    protected abstract void onBambooEnable() throws Exception;

    protected void onBambooDisable() throws Exception {
    }

    /**
     * Reloads the plugin's own files, called by {@link #reloadAll()} after config.yml, messages and gui.yml were
     * reloaded. Re-read settings here and call {@link #setAutoReload} with the new auto-reload setting.
     */
    protected void onReload() {
    }

    /**
     * A few words about what the plugin loaded, shown next to its name in the console when the server starts
     * ({@link StartupMessage}), e.g. {@code "124 spawners placed"}. Numbers are highlighted; colour codes are allowed.
     * Called once on the main thread after every plugin is enabled. Null shows nothing.
     */
    protected String startupSummary() {
        return null;
    }

    @Override
    public final void onEnable() {
        long begin = System.nanoTime();
        startFailure = null;
        BambooCore core = BambooCore.getOrNull();
        if (core == null || !core.isEnabled()) {
            getLogger().severe("bbCore is not enabled. Install bbCore (same version family) and restart.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        if (BambooCore.apiVersion() < requiredCoreApi()) {
            startFailure = "needs a newer bbCore (API " + requiredCoreApi() + "+, installed " + BambooCore.apiVersion() + ")";
            getLogger().severe(getName() + " needs bbCore API " + requiredCoreApi() + "+, but the installed bbCore "
                    + core.getDescription().getVersion() + " provides API " + BambooCore.apiVersion() + ". Update bbCore.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        tasks = new Tasks(this);
        try {
            if (getResource("config.yml") != null) {
                // Adds options introduced by plugin updates without touching the admin's values.
                ConfigUpdater.update(this, "config.yml", configIgnoredPrefixes());
                reloadConfig();
            }
            String mf = messagesFile();
            if (mf != null && getResource(mf) != null) messages = new Messages(this, mf, core.messages());
            else messages = core.messages();
            gui = new GuiConfig(this, guiFile() == null ? "gui.yml" : guiFile());
            onBambooEnable();
            started = true;
        } catch (Throwable t) {
            startFailure = "failed to start: " + StartupMessage.describe(t) + " (error above)";
            getLogger().log(Level.SEVERE, "Failed to enable " + getName() + "; disabling it.", t);
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        core.modules().register(this);
        if (bStatsId() > 0) {
            try {
                // bStats reads its server-wide settings from plugins/bStats, next to the usual plugin folder.
                PluginFolders.withStandardFolder(this, () -> metrics = new Metrics(this, bStatsId()));
            } catch (Throwable t) {
                getLogger().fine("bStats could not start: " + t);
            }
        }
        if (spigotResourceId() > 0 && core.getConfig().getBoolean("update-checker", true)) {
            UpdateChecker.check(this, spigotResourceId());
        }
        enableNanos = System.nanoTime() - begin;
        getLogger().info(getName() + " v" + getDescription().getVersion() + " enabled.");
    }

    @Override
    public final void onDisable() {
        BambooCore core = BambooCore.getOrNull();
        try {
            if (fileWatcher != null) fileWatcher.setEnabled(false, 0);
            if (started) onBambooDisable();
        } catch (Throwable t) {
            getLogger().log(Level.SEVERE, "Error while disabling " + getName(), t);
        } finally {
            started = false;
            stopMetrics();
            if (core != null) {
                core.guis().closeAll(this);
                core.modules().unregister(this);
            }
        }
    }

    /**
     * bStats runs its own thread, which holds on to this plugin: left running, it would keep the whole plugin (every
     * class and everything it loaded) in memory after a {@code /reload}, once per reload.
     */
    private void stopMetrics() {
        Metrics m = metrics;
        metrics = null;
        if (m == null) return;
        try {
            m.shutdown();
        } catch (Throwable t) {
            getLogger().fine("bStats could not stop: " + t);
        }
    }

    // ------------------------------------------------------------------ reloading

    /**
     * Reloads every file of the plugin ({@code /<plugin> reload}, admin menus, automatic reload on edits):
     * config.yml (adding new options, recreating it if deleted), messages, gui.yml, then {@link #onReload()}.
     * Plugins override {@link #onReload()}, not this. (Not final: plugin jars built for API 3 and older declare their
     * own {@code reloadAll()}, and the JVM refuses to load a class that overrides a final method.)
     */
    public void reloadAll() {
        if (getResource("config.yml") != null) ConfigUpdater.update(this, "config.yml", configIgnoredPrefixes());
        reloadConfig();
        BambooCore core = BambooCore.getOrNull();
        if (messages != null && (core == null || messages != core.messages())) messages.reload();
        if (gui != null) gui.reload();
        onReload();
        if (fileWatcher != null) fileWatcher.rebaseline(); // this reload already loaded any pending edit
    }

    /**
     * {@link #reloadAll()}, unless one of the plugin's .yml files has a YAML error: then nothing is reloaded and the
     * previous version stays in use, as with the automatic reload. (Bukkit loads a broken config.yml as an empty one,
     * which would put every option back to its default.) Used by {@code /<plugin> reload} and {@code /bbcore reload all}.
     *
     * @return the broken files, name → one-line error; empty when it reloaded
     */
    public Map<String, String> reloadChecked() {
        Map<String, String> broken = FileWatcher.yamlErrors(getDataFolder().toPath());
        if (broken.isEmpty()) {
            reloadAll();
        } else {
            broken.forEach((file, error) -> getLogger().warning(file + " has a YAML error (" + error
                    + "). Nothing was reloaded; the previous version stays in use until the file is fixed."));
        }
        return broken;
    }

    /**
     * Turns reloading on admin edits of the plugin's .yml files on or off. Call it on enable and in
     * {@link #onReload()} with the plugin's auto-reload setting. An edit runs {@link #reloadAll()} and tells the
     * admins ({@link #adminPermission()}); a file with a YAML error is reported and the previous version kept.
     */
    protected final void setAutoReload(boolean enabled) {
        if (fileWatcher == null) {
            if (!enabled) return;
            fileWatcher = new FileWatcher(this, this::onFilesEdited, this::onFileInvalid);
        }
        fileWatcher.setEnabled(enabled, AUTO_RELOAD_CHECK_TICKS);
    }

    private void onFilesEdited(List<String> files) {
        reloadAll();
        String list = String.join(", ", files);
        getLogger().info("Reloaded after changes to " + list + ".");
        notifyAdmins("admin.auto-reloaded", "files", list);
    }

    private void onFileInvalid(String file, String error) {
        notifyAdmins("admin.auto-reload-error", "file", file, "error", error);
    }

    /** Sends a message to every online player with {@link #adminPermission()}. */
    public void notifyAdmins(String key, Object... placeholders) {
        String permission = adminPermission();
        if (permission == null) return;
        for (Player p : getServer().getOnlinePlayers()) {
            if (p.hasPermission(permission)) messages.send(p, key, placeholders);
        }
    }

    /** Writes config.yml in the background, after an in-game settings change. */
    public void saveConfigAsync() {
        BambooCore.get().writer().write(new File(getDataFolder(), "config.yml"), getConfig().saveToString());
    }

    // ------------------------------------------------------------------ accessors

    /** This plugin's messages (falls back to BambooCore's for shared keys like {@code command.no-permission}). */
    public Messages messages() {
        return messages;
    }

    /** This plugin's gui.yml (see {@link #guiFile()}). */
    public GuiConfig gui() {
        return gui;
    }

    public Tasks tasks() {
        return tasks;
    }

    public BambooCore core() {
        return BambooCore.get();
    }
}
