package it.bamboo.core;

import it.bamboo.core.compat.ClientVersion;
import it.bamboo.core.compat.ServerVersion;
import it.bamboo.core.config.ConfigUpdater;
import it.bamboo.core.economy.CurrencyRegistry;
import it.bamboo.core.economy.Worth;
import it.bamboo.core.gui.GuiListener;
import it.bamboo.core.gui.GuiManager;
import it.bamboo.core.hologram.HologramService;
import it.bamboo.core.input.ChatInput;
import it.bamboo.core.plugin.ModuleRegistry;
import it.bamboo.core.plugin.PluginFolders;
import it.bamboo.core.plugin.StartupMessage;
import it.bamboo.core.scheduler.Tasks;
import it.bamboo.core.storage.AsyncWriter;
import it.bamboo.core.text.Messages;
import it.bamboo.core.text.PapiHook;
import org.bstats.bukkit.Metrics;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;

import java.time.Duration;

/**
 * BambooCore: the shared library plugin of the Bamboo ecosystem.
 * <p>
 * Other plugins reach the services through {@link #get()}: GUIs, chat input, currencies, holograms, messages,
 * async file writing. Each Bamboo plugin declares {@code depend: [bbCore]} and extends
 * {@link it.bamboo.core.plugin.BambooPlugin}.
 */
public final class BambooCore extends JavaPlugin {

    /**
     * Bumped whenever a public API is added. Dependents compare against {@link #apiVersion()} (a method, not this
     * constant, because constants are copied into the dependent's bytecode at compile time).
     */
    public static final int API_VERSION = 9; // 2: FileWatcher, 3: per-player hologram visibility, 4: shared GUI/reload/player-file helpers, 5: PluginFolders, 6: startup message (BambooPlugin#startupSummary), 7: checked reloads (BambooPlugin#reloadChecked, FileWatcher.yamlErrors), 8: OwnedHologram, Hologram#exclude/show(UUID), 9: Worth (Essentials' worth.yml prices)

    /** bbCore's plugin id on bstats.org (each Bamboo plugin has its own, see BambooPlugin#bStatsId). */
    private static final int BSTATS_ID = 35284;

    private static volatile BambooCore instance;

    private Messages messages;
    private Tasks tasks;
    private AsyncWriter writer;
    private GuiManager guiManager;
    private ChatInput chatInput;
    private CurrencyRegistry currencies;
    private Worth worth;
    private Metrics metrics;
    private HologramService holograms;
    private ClientVersion clientVersion;
    private ModuleRegistry modules;

    public BambooCore() {
        // Before anything reads a file: bbCore's folder is plugins/bbPlugins/bbCore, like every Bamboo plugin's.
        PluginFolders.relocate(this);
    }

    @Override
    public void onLoad() {
        instance = this;
    }

    @Override
    public void onEnable() {
        long begin = System.nanoTime();
        instance = this;
        ConfigUpdater.update(this, "config.yml", "currencies.items");
        reloadConfig();

        tasks = new Tasks(this);
        writer = new AsyncWriter(getLogger(), "bbCore-io");
        messages = new Messages(this, "messages.yml", null);
        modules = new ModuleRegistry();
        guiManager = new GuiManager(getConfig().getLong("gui.click-cooldown-ms", 150));
        chatInput = new ChatInput(this);
        currencies = new CurrencyRegistry(this);
        currencies.reload();
        worth = new Worth(this);
        worth.loadNow();
        worth.start(tasks);
        holograms = new HologramService(this);
        clientVersion = new ClientVersion(getLogger());

        PluginManager pm = getServer().getPluginManager();
        pm.registerEvents(new GuiListener(guiManager), this);
        pm.registerEvents(chatInput, this);
        pm.registerEvents(holograms, this);
        pm.registerEvents(currencies, this);

        new CoreCommand(this).register();

        if (getConfig().getBoolean("startup-message", true)) {
            // The summary of every Bamboo plugin, printed once they have all started.
            new StartupMessage(this, System.nanoTime() - begin).schedule();
        } else {
            getLogger().info("bbCore v" + getDescription().getVersion() + " enabled (API " + API_VERSION
                    + ", server " + ServerVersion.current() + ", currencies: " + String.join(", ", currencies.ids()) + ").");
        }

        // bStats (bbCore's own id). Never let a metrics failure take bbCore, and every plugin needing it, down.
        try {
            PluginFolders.withStandardFolder(this, () -> metrics = new Metrics(this, BSTATS_ID));
        } catch (Throwable t) {
            getLogger().fine("bStats could not start: " + t);
        }
    }

    @Override
    public void onDisable() {
        // bStats' thread holds on to bbCore: left running, a /reload would keep this whole copy of bbCore in memory.
        if (metrics != null) {
            try {
                metrics.shutdown();
            } catch (Throwable t) {
                getLogger().fine("bStats could not stop: " + t);
            }
            metrics = null;
        }
        if (guiManager != null) guiManager.closeAll();
        if (holograms != null) holograms.removeAll();
        if (chatInput != null) chatInput.clear();
        if (worth != null) worth.stop();
        if (writer != null) writer.shutdown(Duration.ofSeconds(30));
        instance = null;
    }

    /** Reloads BambooCore's own config and messages (dependent plugins are not touched). */
    public void reloadCore() {
        ConfigUpdater.update(this, "config.yml", "currencies.items");
        reloadConfig();
        messages.reload();
        currencies.reload();
        holograms.reloadSettings();
        chatInput.reload();
        guiManager.setClickCooldownMs(getConfig().getLong("gui.click-cooldown-ms", 150));
        PapiHook.reset();
        worth.loadNow();
    }

    // ------------------------------------------------------------------ access

    /** @throws IllegalStateException if BambooCore is not loaded */
    public static BambooCore get() {
        BambooCore c = instance;
        if (c == null) throw new IllegalStateException("bbCore is not loaded");
        return c;
    }

    /** @return the instance, or null if BambooCore is not loaded. */
    public static BambooCore getOrNull() {
        return instance;
    }

    /** API version of the BambooCore actually installed (see {@link #API_VERSION}). */
    public static int apiVersion() {
        return API_VERSION;
    }

    public Messages messages() {
        return messages;
    }

    public Tasks tasks() {
        return tasks;
    }

    public AsyncWriter writer() {
        return writer;
    }

    public GuiManager guis() {
        return guiManager;
    }

    public ChatInput chatInput() {
        return chatInput;
    }

    public CurrencyRegistry currencies() {
        return currencies;
    }

    /** What items sell for in Essentials' worth.yml (the prices of /sell), for plugins that sell items. */
    public Worth worth() {
        return worth;
    }

    public HologramService holograms() {
        return holograms;
    }

    public ClientVersion clientVersion() {
        return clientVersion;
    }

    public ModuleRegistry modules() {
        return modules;
    }
}
