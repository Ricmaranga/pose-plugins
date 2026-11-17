package it.bamboo.battlepass;

import it.bamboo.battlepass.command.BattlepassCommand;
import it.bamboo.battlepass.config.BattlepassSettings;
import it.bamboo.battlepass.config.GuiConfig;
import it.bamboo.battlepass.listener.PlayerListener;
import it.bamboo.battlepass.service.PlaytimeTracker;
import it.bamboo.battlepass.service.ProgressService;
import it.bamboo.battlepass.service.RewardService;
import it.bamboo.battlepass.storage.PassStore;
import it.bamboo.battlepass.storage.PlayerDataStore;
import it.bamboo.core.config.ConfigUpdater;
import it.bamboo.core.config.FileWatcher;
import it.bamboo.core.plugin.BambooPlugin;
import org.bukkit.entity.Player;

import java.util.List;

/**
 * bbBattlepass: seasonal battle passes. Players earn XP (playtime, or any plugin/store through {@code /battlepass xp}),
 * level up, and claim a free and a premium reward per level; admins build passes in game or in {@code passes.yml}.
 */
public final class BambooBattlepass extends BambooPlugin {

    public static final String ADMIN_PERMISSION = "bbbattlepass.admin";
    /** How often edited .yml files are looked for; an edit is loaded on the check after it is first seen. */
    private static final long AUTO_RELOAD_CHECK_TICKS = 40L;

    private BattlepassSettings settings;
    private GuiConfig gui;
    private PassStore passes;
    private PlayerDataStore players;
    private ProgressService progress;
    private RewardService rewards;
    private PlaytimeTracker playtime;
    private FileWatcher fileWatcher;

    @Override
    protected int requiredCoreApi() {
        return 2; // FileWatcher
    }

    @Override
    protected void onBambooEnable() {
        settings = BattlepassSettings.load(getConfig());
        gui = new GuiConfig(this);
        passes = new PassStore(this);
        players = new PlayerDataStore(this);
        progress = new ProgressService(this);
        rewards = new RewardService(this);
        playtime = new PlaytimeTracker(this);
        playtime.start();

        getServer().getPluginManager().registerEvents(new PlayerListener(this), this);
        new BattlepassCommand(this).register();

        fileWatcher = new FileWatcher(this, this::onFilesEdited, this::onFileInvalid);
        fileWatcher.setEnabled(settings.autoReload(), AUTO_RELOAD_CHECK_TICKS);
    }

    @Override
    protected void onBambooDisable() {
        if (fileWatcher != null) fileWatcher.setEnabled(false, 0);
        if (playtime != null) playtime.stop();
        if (players != null) players.saveAllNow();
    }

    /** Reloads config.yml, gui.yml, messages.yml and passes.yml. Player progress is untouched. */
    public void reloadAll() {
        ConfigUpdater.update(this, "config.yml", configIgnoredPrefixes());
        reloadConfig();
        settings = BattlepassSettings.load(getConfig());
        messages().reload();
        gui.reload();
        passes.load();
        if (fileWatcher != null) {
            fileWatcher.setEnabled(settings.autoReload(), AUTO_RELOAD_CHECK_TICKS);
            fileWatcher.rebaseline(); // a manual reload already loaded any pending edit
        }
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

    private void notifyAdmins(String key, Object... placeholders) {
        for (Player p : getServer().getOnlinePlayers()) {
            if (p.hasPermission(ADMIN_PERMISSION)) messages().send(p, key, placeholders);
        }
    }

    // ------------------------------------------------------------------ accessors

    public BattlepassSettings settings() {
        return settings;
    }

    public GuiConfig gui() {
        return gui;
    }

    public PassStore passes() {
        return passes;
    }

    public PlayerDataStore players() {
        return players;
    }

    public ProgressService progress() {
        return progress;
    }

    public RewardService rewards() {
        return rewards;
    }

    public PlaytimeTracker playtime() {
        return playtime;
    }
}
