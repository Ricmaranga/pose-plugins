package it.bamboo.battlepass;

import it.bamboo.battlepass.command.BattlepassCommand;
import it.bamboo.battlepass.config.BattlepassSettings;
import it.bamboo.battlepass.listener.PlayerListener;
import it.bamboo.battlepass.service.PlaytimeTracker;
import it.bamboo.battlepass.service.ProgressService;
import it.bamboo.battlepass.service.RewardService;
import it.bamboo.battlepass.storage.PassStore;
import it.bamboo.battlepass.storage.PlayerDataStore;
import it.bamboo.core.plugin.BambooPlugin;

/**
 * bbBattlepass: seasonal battle passes. Players earn XP (playtime, or any plugin/store through {@code /battlepass xp}),
 * level up, and claim a free and a premium reward per level; admins build passes in game or in {@code passes.yml}.
 */
public final class BambooBattlepass extends BambooPlugin {

    public static final String ADMIN_PERMISSION = "bbbattlepass.admin";

    private BattlepassSettings settings;
    private PassStore passes;
    private PlayerDataStore players;
    private ProgressService progress;
    private RewardService rewards;
    private PlaytimeTracker playtime;

    @Override
    protected int requiredCoreApi() {
        return 4; // shared gui.yml, reload, GUI and player-file helpers
    }

    @Override
    protected String adminPermission() {
        return ADMIN_PERMISSION;
    }

    @Override
    protected void onBambooEnable() {
        settings = BattlepassSettings.load(getConfig());
        passes = new PassStore(this);
        players = new PlayerDataStore(this);
        progress = new ProgressService(this);
        rewards = new RewardService(this);
        playtime = new PlaytimeTracker(this);
        playtime.start();

        getServer().getPluginManager().registerEvents(new PlayerListener(this), this);
        new BattlepassCommand(this).register();

        setAutoReload(settings.autoReload());
    }

    @Override
    protected void onBambooDisable() {
        if (playtime != null) playtime.stop();
        if (players != null) players.saveAllNow();
    }

    /** {@link #reloadAll()} already reloaded config.yml, gui.yml and messages.yml. Player progress is untouched. */
    @Override
    protected void onReload() {
        settings = BattlepassSettings.load(getConfig());
        passes.load();
        setAutoReload(settings.autoReload());
    }

    // ------------------------------------------------------------------ accessors

    public BattlepassSettings settings() {
        return settings;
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
