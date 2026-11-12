package it.bamboo.trophies;

import it.bamboo.core.BambooCore;
import it.bamboo.core.config.ConfigUpdater;
import it.bamboo.core.config.FileWatcher;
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
import org.bukkit.entity.Player;
import org.bukkit.plugin.PluginManager;

import java.io.File;
import java.util.List;

/**
 * bbTrophies: collectible trophies players unlock and place in a showcase GUI, with an in-game admin editor.
 * Successor of Trophies 2.x; on first start it imports {@code plugins/Trophies} (see {@link LegacyImport}).
 */
public final class BambooTrophies extends BambooPlugin {

    public static final String ADMIN_PERMISSION = "bbtrophies.admin";
    /** How often edited .yml files are looked for; an edit is loaded on the check after it is first seen. */
    private static final long AUTO_RELOAD_CHECK_TICKS = 40L;

    private TrophiesSettings settings;
    private TrophyStore trophies;
    private PlayerDataStore players;
    private TrophyItems items;
    private ParticleEffects particles;
    private PlacementService placement;
    private FileWatcher fileWatcher;

    @Override
    protected int requiredCoreApi() {
        return 2; // FileWatcher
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

        fileWatcher = new FileWatcher(this, this::onFilesEdited, this::onFileInvalid);
        fileWatcher.setEnabled(settings.autoReload, AUTO_RELOAD_CHECK_TICKS);

        if (pm.getPlugin("Trophies") != null) {
            getLogger().warning("The old Trophies plugin is installed too. Remove its jar: bbTrophies replaces it "
                    + "and both use /trophies.");
            tasks().later(() -> notifyAdmins("admin.old-plugin-installed"), 100L);
        }
    }

    @Override
    protected void onBambooDisable() {
        if (fileWatcher != null) fileWatcher.setEnabled(false, 0);
        if (players != null) players.saveAllNow();
    }

    /** Reloads config.yml, messages.yml and trophies.yml. */
    public void reloadAll() {
        ConfigUpdater.update(this, "config.yml", configIgnoredPrefixes());
        reloadConfig();
        settings = TrophiesSettings.load(getConfig(), getLogger());
        messages().reload();
        trophies.load();
        if (fileWatcher != null) {
            fileWatcher.setEnabled(settings.autoReload, AUTO_RELOAD_CHECK_TICKS);
            fileWatcher.rebaseline(); // a manual reload already loaded any pending edit
        }
    }

    /** Saves config.yml after an in-game settings change and applies it at once. */
    public void saveSettings() {
        BambooCore.get().writer().write(new File(getDataFolder(), "config.yml"), getConfig().saveToString());
        settings = TrophiesSettings.load(getConfig(), getLogger());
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
