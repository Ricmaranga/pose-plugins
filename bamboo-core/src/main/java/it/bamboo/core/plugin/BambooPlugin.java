package it.bamboo.core.plugin;

import it.bamboo.core.BambooCore;
import it.bamboo.core.config.ConfigUpdater;
import it.bamboo.core.scheduler.Tasks;
import it.bamboo.core.text.Messages;
import it.bamboo.core.update.UpdateChecker;
import org.bstats.bukkit.Metrics;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.logging.Level;

/**
 * Base class for every Bamboo plugin.
 * <p>
 * Handles what used to be copy-pasted in each plugin: core presence and API-version check, messages file,
 * bStats, update check, safe enable (an exception disables the plugin cleanly instead of leaving it half-loaded),
 * and closing the plugin's GUIs on disable.
 * <p>
 * Subclasses implement {@link #onBambooEnable()} / {@link #onBambooDisable()} instead of onEnable/onDisable.
 * plugin.yml must contain {@code depend: [bbCore]}.
 */
public abstract class BambooPlugin extends JavaPlugin {

    private Messages messages;
    private Tasks tasks;
    private boolean started;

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

    /** config.yml sections whose entries admins add/remove themselves; see {@link ConfigUpdater}. */
    protected String[] configIgnoredPrefixes() {
        return new String[0];
    }

    protected abstract void onBambooEnable() throws Exception;

    protected void onBambooDisable() throws Exception {
    }

    @Override
    public final void onEnable() {
        BambooCore core = BambooCore.getOrNull();
        if (core == null || !core.isEnabled()) {
            getLogger().severe("bbCore is not enabled. Install bbCore (same version family) and restart.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        if (BambooCore.apiVersion() < requiredCoreApi()) {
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
            onBambooEnable();
            started = true;
        } catch (Throwable t) {
            getLogger().log(Level.SEVERE, "Failed to enable " + getName() + "; disabling it.", t);
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        core.modules().register(this);
        if (bStatsId() > 0) {
            try {
                new Metrics(this, bStatsId());
            } catch (Throwable t) {
                getLogger().fine("bStats could not start: " + t);
            }
        }
        if (spigotResourceId() > 0 && core.getConfig().getBoolean("update-checker", true)) {
            UpdateChecker.check(this, spigotResourceId());
        }
        getLogger().info(getName() + " v" + getDescription().getVersion() + " enabled.");
    }

    @Override
    public final void onDisable() {
        BambooCore core = BambooCore.getOrNull();
        try {
            if (started) onBambooDisable();
        } catch (Throwable t) {
            getLogger().log(Level.SEVERE, "Error while disabling " + getName(), t);
        } finally {
            started = false;
            if (core != null) {
                core.guis().closeAll(this);
                core.modules().unregister(this);
            }
        }
    }

    /** This plugin's messages (falls back to BambooCore's for shared keys like {@code command.no-permission}). */
    public Messages messages() {
        return messages;
    }

    public Tasks tasks() {
        return tasks;
    }

    public BambooCore core() {
        return BambooCore.get();
    }
}
