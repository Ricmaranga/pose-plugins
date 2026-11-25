package it.bamboo.trophies;

import it.bamboo.core.plugin.BambooPlugin;
import it.bamboo.trophies.command.TrophiesCommand;
import it.bamboo.trophies.config.TrophiesSettings;
import it.bamboo.trophies.listener.PlayerListener;
import it.bamboo.trophies.listener.TrophyItemListener;
import it.bamboo.trophies.service.ParticleEffects;
import it.bamboo.trophies.service.PlacementService;
import it.bamboo.trophies.service.TrophyItems;
import it.bamboo.trophies.storage.LegacyImport;
import it.bamboo.trophies.storage.PlayerDataStore;
import it.bamboo.trophies.storage.TrophyStore;
import org.bukkit.plugin.PluginManager;

/**
 * bbTrophies: collectible trophies players unlock and place in a showcase GUI, with an in-game admin editor.
 * Successor of Trophies 2.x; on first start it imports {@code plugins/Trophies} (see {@link LegacyImport}).
 */
public final class BambooTrophies extends BambooPlugin {

    public static final String ADMIN_PERMISSION = "bbtrophies.admin";

    private TrophiesSettings settings;
    private TrophyStore trophies;
    private PlayerDataStore players;
    private TrophyItems items;
    private ParticleEffects particles;
    private PlacementService placement;

    @Override
    protected int requiredCoreApi() {
        return 5; // 4: shared reload, GUI and player-file helpers, 5: PluginFolders (the Trophies 2.x import)
    }

    @Override
    protected String startupSummary() {
        int n = trophies.ids().size();
        return n == 0 ? "no trophies yet" : n + (n == 1 ? " trophy" : " trophies");
    }

    @Override
    protected String adminPermission() {
        return ADMIN_PERMISSION;
    }

    /** Same bStats page as Trophies 2.x. */
    @Override
    protected int bStatsId() {
        return 25989;
    }

    /** Same SpigotMC resource as Trophies 2.x, for update checks. */
    @Override
    protected int spigotResourceId() {
        return 125457;
    }

    /** Per-slot colours are admin-managed entries: a deleted one must not come back on restart. */
    @Override
    protected String[] configIgnoredPrefixes() {
        return new String[]{"showcase.empty-slot.slots"};
    }

    @Override
    protected void onBambooEnable() {
        LegacyImport.runIfNeeded(this);
        settings = TrophiesSettings.load(getConfig(), getLogger());
        trophies = new TrophyStore(this);
        players = new PlayerDataStore(this);
        items = new TrophyItems(this);
        particles = new ParticleEffects(this);
        placement = new PlacementService(this);

        PluginManager pm = getServer().getPluginManager();
        pm.registerEvents(new TrophyItemListener(this), this);
        pm.registerEvents(new PlayerListener(this), this);
        new TrophiesCommand(this).register();

        setAutoReload(settings.autoReload);

        if (pm.getPlugin("Trophies") != null) {
            getLogger().warning("The old Trophies plugin is installed too. Remove its jar: bbTrophies replaces it "
                    + "and both use /trophies.");
            tasks().later(() -> notifyAdmins("admin.old-plugin-installed"), 100L);
        }
    }

    @Override
    protected void onBambooDisable() {
        if (players != null) players.saveAllNow();
    }

    /** {@link #reloadAll()} already reloaded config.yml and messages.yml; trophies.yml is ours. */
    @Override
    protected void onReload() {
        settings = TrophiesSettings.load(getConfig(), getLogger());
        trophies.load();
        setAutoReload(settings.autoReload);
    }

    /** Saves config.yml after an in-game settings change and applies it at once. */
    public void saveSettings() {
        saveConfigAsync();
        settings = TrophiesSettings.load(getConfig(), getLogger());
    }

    // ------------------------------------------------------------------ accessors

    public TrophiesSettings settings() {
        return settings;
    }

    public TrophyStore trophies() {
        return trophies;
    }

    public PlayerDataStore players() {
        return players;
    }

    public TrophyItems items() {
        return items;
    }

    public ParticleEffects particles() {
        return particles;
    }

    public PlacementService placement() {
        return placement;
    }
}
