package it.bamboo.minions;

import it.bamboo.core.BambooCore;
import it.bamboo.core.config.YamlFile;
import it.bamboo.core.economy.Worth;
import it.bamboo.core.plugin.BambooPlugin;
import it.bamboo.minions.command.MinionsCommand;
import it.bamboo.minions.gui.MinionMenu;
import it.bamboo.minions.listener.ChunkListener;
import it.bamboo.minions.listener.FieldListener;
import it.bamboo.minions.listener.MinionListener;
import it.bamboo.minions.listener.PlaceListener;
import it.bamboo.minions.model.Minion;
import it.bamboo.minions.model.MinionCatalog;
import it.bamboo.minions.model.MinionType;
import it.bamboo.minions.service.MinionItems;
import it.bamboo.minions.service.MinionRegistry;
import it.bamboo.minions.service.MinionService;
import it.bamboo.minions.service.MinionTicker;
import it.bamboo.minions.service.SellPrices;
import it.bamboo.minions.storage.MinionRepository;
import org.bukkit.NamespacedKey;
import org.bukkit.plugin.PluginManager;

import java.util.Set;
import java.util.TreeSet;
import java.util.logging.Level;

/**
 * bbMinions: minions that farm a crop on the field around them. Players place one, give it a field of soil, and
 * collect or sell what it harvests; tiers make it faster with more storage, fertilizer speeds it up for a while and
 * auto-sell sells its storage by itself. It keeps farming while nobody is near ({@code away}).
 */
public final class BambooMinions extends BambooPlugin {

    public static final String USE = "bbminions.use";
    public static final String SHOP = "bbminions.shop";
    public static final String ADMIN = "bbminions.admin";

    private NamespacedKey minionKey;
    private YamlFile minionsFile;
    private MinionsSettings settings;
    private SellPrices prices;
    private MinionCatalog catalog;
    private MinionRegistry registry;
    private MinionRepository repository;
    private MinionItems items;
    private MinionService service;
    private MinionTicker ticker;

    @Override
    protected int requiredCoreApi() {
        return 9; // 4: gui(), reloadAll/setAutoReload, SoundEffect; 8: OwnedHologram (the owner's line); 9: Worth (Essentials)
    }

    @Override
    protected String adminPermission() {
        return ADMIN;
    }

    /** Price and fertilizer entries an admin deleted stay deleted (config.yml gets new options on updates). */
    @Override
    protected String[] configIgnoredPrefixes() {
        return new String[]{"sell.prices", "fertilizer.items"};
    }

    @Override
    protected String startupSummary() {
        int n = registry.size(), types = catalog.types().size();
        return (n == 0 ? "no minions placed yet" : n + (n == 1 ? " minion" : " minions") + " placed")
                + ", " + types + (types == 1 ? " type" : " types");
    }

    @Override
    protected void onBambooEnable() throws Exception {
        minionKey = new NamespacedKey(this, "minion");
        // Not auto-updated: minion types and tiers an admin deleted must stay deleted.
        minionsFile = new YamlFile(this, "minions.yml", false);
        loadSettings();
        catalog = MinionCatalog.read(minionsFile.get(), getLogger());
        registry = new MinionRegistry();
        repository = new MinionRepository(this);
        for (Minion m : repository.loadAll()) registry.add(m);
        items = new MinionItems(this);
        service = new MinionService(this);
        getLogger().info("Loaded " + registry.size() + " minions and " + catalog.types().size() + " minion types.");
        warnAboutMissingTypes();

        PluginManager pm = getServer().getPluginManager();
        pm.registerEvents(new PlaceListener(this), this);
        pm.registerEvents(new MinionListener(this), this);
        pm.registerEvents(new FieldListener(this), this);
        pm.registerEvents(new ChunkListener(this), this);
        new MinionsCommand(this).register();

        // A /setworth changes what the storage is worth: the open menus show it.
        core().worth().onChange(this, () -> refreshMenus(null));
        ticker = new MinionTicker(this);
        ticker.start();
        setAutoReload(settings.autoReload());
        // Chunks already loaded (spawn chunks, /reload) never send a ChunkLoadEvent.
        tasks().later(() -> {
            for (Minion m : registry.all()) if (m.pos().isLoaded()) service.activate(m);
        }, 1L);
    }

    @Override
    protected void onBambooDisable() {
        if (ticker != null) ticker.stop();
        if (service != null && registry != null) {
            try {
                service.shutdown();
            } catch (RuntimeException e) {
                getLogger().log(Level.SEVERE, "Could not save the minions", e);
            }
        }
        if (repository != null) repository.close();
    }

    /** config.yml, gui.yml and messages.yml were reloaded; minions.yml is ours. Loaded minions are shown again. */
    @Override
    protected void onReload() {
        minionsFile.reload();
        loadSettings();
        catalog = MinionCatalog.read(minionsFile.get(), getLogger());
        warnAboutMissingTypes();
        service.respawnAll();
        refreshMenus(null);
        setAutoReload(settings.autoReload());
    }

    /** config.yml, and the sell prices it says to use (EssentialsX's worth.yml and/or its own list). */
    private void loadSettings() {
        settings = MinionsSettings.load(getConfig(), getLogger());
        Worth worth = BambooCore.get().worth();
        prices = new SellPrices(settings, m -> {
            Double p = worth.price(m);
            return p == null ? 0 : p;
        }, worth::exists);
        if (settings.priceSource() == MinionsSettings.PriceSource.BBMINIONS) return;
        if (worth.exists()) {
            getLogger().info("Sell prices: " + worth.size() + " items from EssentialsX worth.yml"
                    + (settings.priceSource() == MinionsSettings.PriceSource.BOTH ? ", the rest from config.yml." : "."));
        } else if (settings.priceSource() == MinionsSettings.PriceSource.ESSENTIALS) {
            getLogger().warning("config.yml: sell.source is 'essentials' but " + worth.file().getPath()
                    + " doesn't exist, so nothing can be sold.");
        }
    }

    private void warnAboutMissingTypes() {
        Set<String> missing = new TreeSet<>();
        for (Minion m : registry.all()) if (catalog.type(m.type()) == null) missing.add(m.type());
        if (!missing.isEmpty()) {
            getLogger().warning("Some placed minions have a type that minions.yml doesn't have any more: "
                    + String.join(", ", missing) + ". They stay saved, but don't appear or farm until the type is back.");
        }
    }

    /** Redraws the open menus that show this minion (null: all of them). */
    public void refreshMenus(Minion m) {
        try {
            MinionMenu.refreshAll(m);
        } catch (RuntimeException e) {
            getLogger().log(Level.WARNING, "Could not redraw a minion menu", e);
        }
    }

    /** Whether the shop has anything to sell. */
    public boolean shopHasTypes() {
        for (MinionType t : catalog.types()) if (t.price() != null) return true;
        return false;
    }

    // ------------------------------------------------------------------ accessors

    public NamespacedKey minionKey() {
        return minionKey;
    }

    public MinionsSettings settings() {
        return settings;
    }

    /** What items sell for: EssentialsX's worth.yml and/or {@code sell.prices} ({@code sell.source}). */
    public SellPrices prices() {
        return prices;
    }

    public MinionCatalog catalog() {
        return catalog;
    }

    public MinionRegistry registry() {
        return registry;
    }

    public MinionRepository repository() {
        return repository;
    }

    public MinionItems items() {
        return items;
    }

    public MinionService service() {
        return service;
    }
}
