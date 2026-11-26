package it.bamboo.spawners;

import it.bamboo.core.plugin.BambooPlugin;
import it.bamboo.core.util.BlockPos;
import it.bamboo.spawners.api.SpawnersAPI;
import it.bamboo.spawners.command.SpawnersCommand;
import it.bamboo.spawners.config.LootConfig;
import it.bamboo.spawners.config.SellConfig;
import it.bamboo.spawners.config.ShopConfig;
import it.bamboo.spawners.config.SpawnersSettings;
import it.bamboo.spawners.config.UpgradeConfig;
import it.bamboo.spawners.listener.BlockListener;
import it.bamboo.spawners.listener.ChunkListener;
import it.bamboo.spawners.listener.InteractListener;
import it.bamboo.spawners.listener.ProtectionListener;
import it.bamboo.spawners.model.SpawnerData;
import it.bamboo.spawners.service.AccessService;
import it.bamboo.spawners.service.ChestLinkService;
import it.bamboo.spawners.service.Feedback;
import it.bamboo.spawners.service.LimitService;
import it.bamboo.spawners.service.Names;
import it.bamboo.spawners.service.SellService;
import it.bamboo.spawners.service.ShopService;
import it.bamboo.spawners.service.SpawnerRemover;
import it.bamboo.spawners.service.SpawnerApplier;
import it.bamboo.spawners.service.SpawnerItems;
import it.bamboo.spawners.service.SpawnerLifecycle;
import it.bamboo.spawners.service.SpawnerRegistry;
import it.bamboo.spawners.service.StackService;
import it.bamboo.spawners.service.UnlockService;
import it.bamboo.spawners.service.UpgradeService;
import it.bamboo.spawners.service.HologramLookTracker;
import it.bamboo.spawners.service.MobHeads;
import it.bamboo.spawners.service.ViewUpdater;
import it.bamboo.spawners.service.VirtualLootTicker;
import it.bamboo.spawners.storage.SpawnerRepository;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.List;

/**
 * BambooSpawners: upgradable, stackable spawners with a GUI shop, virtual loot storage and chest output.
 * Everything players can buy is driven by {@code upgrades.yml} / {@code shop.yml} and editable with {@code /spawners admin}.
 */
public final class BambooSpawners extends BambooPlugin {

    public static final String ADMIN_PERMISSION = "bbspawners.admin";
    private static final long WORTH_CHECK_TICKS = 100L;

    private SpawnersSettings settings;
    private UpgradeConfig upgrades;
    private ShopConfig shop;
    private LootConfig loot;
    private SellConfig sell;

    private SpawnerRepository repository;
    private SpawnerRegistry registry;
    private Names names;
    private SpawnerItems items;
    private SpawnerApplier applier;
    private UnlockService unlocks;
    private AccessService access;
    private UpgradeService upgradeService;
    private StackService stacks;
    private LimitService limits;
    private VirtualLootTicker ticker;
    private ChestLinkService chestLinks;
    private ViewUpdater views;
    private SpawnerLifecycle lifecycle;
    private SellService sellService;
    private ShopService shopService;
    private SpawnerRemover remover;
    private Feedback feedback;
    private BukkitTask autosave;
    private BukkitTask worthCheck;
    private HologramLookTracker lookTracker;
    private MobHeads heads;
    private BukkitTask pendingUpgradeSave;
    private BukkitTask pendingShopSave;
    private BukkitTask pendingSettingsApply;

    @Override
    protected int requiredCoreApi() {
        return 8; // 3: per-player hologram visibility, 4: shared gui.yml, reload and GUI helpers, 5: PluginFolders, 8: OwnedHologram
    }

    @Override
    protected String startupSummary() {
        int n = registry.size();
        return n == 0 ? "no spawners placed yet" : n + (n == 1 ? " spawner" : " spawners") + " placed";
    }

    @Override
    protected String adminPermission() {
        return ADMIN_PERMISSION;
    }

    /** bStats id; BambooPlugin starts metrics with bbCore's relocated bStats copy once enabling succeeded. */
    @Override
    protected int bStatsId() {
        return 35285;
    }

    @Override
    protected void onBambooEnable() throws Exception {
        settings = SpawnersSettings.load(getConfig(), getLogger());
        upgrades = new UpgradeConfig(this);
        shop = new ShopConfig(this);
        loot = new LootConfig(this);
        sell = new SellConfig(this);
        heads = new MobHeads(this);
        heads.reload();

        repository = new SpawnerRepository(this);
        registry = new SpawnerRegistry();
        names = new Names(messages());
        items = new SpawnerItems(this);
        applier = new SpawnerApplier(this);
        unlocks = new UnlockService(repository);
        access = new AccessService(unlocks);
        upgradeService = new UpgradeService(this);
        stacks = new StackService(this);
        limits = new LimitService(this);
        ticker = new VirtualLootTicker(this);
        chestLinks = new ChestLinkService(this);
        views = new ViewUpdater(this);
        lookTracker = new HologramLookTracker(this);
        lifecycle = new SpawnerLifecycle(this);
        sellService = new SellService(this);
        shopService = new ShopService(this);
        remover = new SpawnerRemover(this);
        feedback = new Feedback(this);

        List<SpawnerData> loaded = repository.loadAll();
        for (SpawnerData d : loaded) registry.add(d);
        registry.drainDeletes(); // loading is not a change
        unlocks.load(repository.loadUnlocks());
        getLogger().info("Loaded " + loaded.size() + " spawners.");

        PluginManager pm = getServer().getPluginManager();
        pm.registerEvents(new BlockListener(this), this);
        pm.registerEvents(new InteractListener(this), this);
        pm.registerEvents(new ProtectionListener(this), this);
        pm.registerEvents(new ChunkListener(this), this);
        pm.registerEvents(lookTracker, this);

        new SpawnersCommand(this).register();
        getServer().getServicesManager().register(SpawnersAPI.class, new ApiImpl(this), this, ServicePriority.Normal);

        ticker.start();
        views.start();
        lookTracker.start();
        startAutosave();
        setAutoReload(settings.autoReload);
        // EssentialsX's worth.yml is outside our folder, so the file watcher doesn't see /setworth: poll it.
        worthCheck = tasks().timer(() -> {
            if (sell.usesEssentials()) sell.worth().checkForChanges(tasks(), this::afterSellPricesChange);
        }, WORTH_CHECK_TICKS, WORTH_CHECK_TICKS);

        // Spawners in chunks that are already loaded (spawn chunks, /reload) never get a ChunkLoadEvent.
        tasks().later(() -> {
            for (SpawnerData d : new ArrayList<>(registry.all())) {
                if (d.pos().isLoaded()) lifecycle.onLoaded(d);
            }
        }, 1L);
    }

    @Override
    protected void onBambooDisable() {
        // Admin edits still waiting for their debounce: write them now (BambooCore's writer drains its queue on shutdown).
        if (pendingUpgradeSave != null) {
            pendingUpgradeSave.cancel();
            upgrades.save();
        }
        if (pendingShopSave != null) {
            pendingShopSave.cancel();
            shop.save();
        }
        if (pendingSettingsApply != null) pendingSettingsApply.cancel();
        if (autosave != null) autosave.cancel();
        if (worthCheck != null) worthCheck.cancel();
        if (ticker != null) ticker.stop();
        if (lookTracker != null) lookTracker.stop();
        if (views != null) views.stop();
        getServer().getServicesManager().unregisterAll(this);
        if (registry != null && repository != null) {
            flush(true);
            for (SpawnerData d : registry.all()) views.hide(d);
        }
        if (repository != null) repository.close();
    }

    /** Sell prices changed outside a full reload (worth.yml): refresh the storage values on holograms and menus. */
    private void afterSellPricesChange() {
        for (SpawnerData d : registry.all()) {
            if (d.hasVirtualStorage()) views.request(d);
        }
    }

    private void startAutosave() {
        if (autosave != null) autosave.cancel();
        long period = settings.autosaveSeconds * 20L;
        autosave = tasks().timer(() -> flush(false), period, period);
    }

    /** Writes every changed spawner and pending deletion to the database. */
    public void flush(boolean blocking) {
        List<SpawnerData> dirty = registry.drainDirty();
        List<BlockPos> deleted = registry.drainDeletes();
        if (dirty.isEmpty() && deleted.isEmpty()) return;
        List<SpawnerRepository.Snapshot> snaps = new ArrayList<>(dirty.size());
        for (SpawnerData d : dirty) snaps.add(SpawnerRepository.Snapshot.of(d));
        repository.write(snaps, deleted, blocking);
    }

    /**
     * {@link #reloadAll()} already reloaded config.yml, gui.yml and messages.yml: reload the other files and re-apply
     * the result to all loaded spawners.
     */
    @Override
    protected void onReload() {
        settings = SpawnersSettings.load(getConfig(), getLogger());
        upgrades.reload();
        shop.reload();
        loot.reload();
        sell.reload();
        heads.reload();
        afterSettingsChange();
    }

    /** Applies settings changes (from /spawners reload or the settings editor) to the running state. */
    public void afterSettingsChange() {
        ticker.start();
        startAutosave();
        setAutoReload(settings.autoReload);
        for (SpawnerData d : new ArrayList<>(registry.all())) {
            if (d.pos().isLoaded()) lifecycle.reapply(d);
        }
        lookTracker.start(); // before the rebuild, so it can't remove the holograms an ALWAYS rebuild creates
        views.rebuildAll();
    }

    /** Called after an admin edits upgrades.yml in game: re-apply stats to every loaded spawner. */
    public void afterUpgradesChange() {
        for (SpawnerData d : new ArrayList<>(registry.all())) {
            if (d.pos().isLoaded()) lifecycle.reapply(d);
        }
    }

    // ------------------------------------------------------------------ admin edits (debounced)

    /**
     * Saves upgrades.yml and re-applies stats one second after the LAST edit. Players see new prices/rules at once
     * (they are read from memory); only the block re-application is batched, so fast clicking in the editor
     * doesn't re-write every loaded spawner on each click.
     */
    public void scheduleUpgradesSave() {
        if (pendingUpgradeSave != null) pendingUpgradeSave.cancel();
        pendingUpgradeSave = tasks().later(() -> {
            pendingUpgradeSave = null;
            upgrades.save();
            afterUpgradesChange();
        }, 20L);
    }

    public void scheduleShopSave() {
        if (pendingShopSave != null) pendingShopSave.cancel();
        pendingShopSave = tasks().later(() -> {
            pendingShopSave = null;
            shop.save();
        }, 20L);
    }

    /** Writes config.yml (async), rebuilds the settings view now, re-applies to spawners after a short delay. */
    public void saveSettings() {
        saveConfigAsync();
        settings = SpawnersSettings.load(getConfig(), getLogger());
        if (pendingSettingsApply != null) pendingSettingsApply.cancel();
        pendingSettingsApply = tasks().later(() -> {
            pendingSettingsApply = null;
            afterSettingsChange();
        }, 20L);
    }

    // ------------------------------------------------------------------ accessors

    public SpawnersSettings settings() {
        return settings;
    }

    public UpgradeConfig upgrades() {
        return upgrades;
    }

    public ShopConfig shop() {
        return shop;
    }

    public LootConfig loot() {
        return loot;
    }

    public SellConfig sell() {
        return sell;
    }

    public MobHeads heads() {
        return heads;
    }

    public SpawnerRepository repository() {
        return repository;
    }

    public SpawnerRegistry registry() {
        return registry;
    }

    public Names names() {
        return names;
    }

    public SpawnerItems items() {
        return items;
    }

    public SpawnerApplier applier() {
        return applier;
    }

    public UnlockService unlocks() {
        return unlocks;
    }

    public AccessService access() {
        return access;
    }

    public UpgradeService upgradeService() {
        return upgradeService;
    }

    public StackService stacks() {
        return stacks;
    }

    public LimitService limits() {
        return limits;
    }

    public VirtualLootTicker ticker() {
        return ticker;
    }

    public ChestLinkService chestLinks() {
        return chestLinks;
    }

    public ViewUpdater views() {
        return views;
    }

    public SpawnerLifecycle lifecycle() {
        return lifecycle;
    }

    public SellService sellService() {
        return sellService;
    }

    public ShopService shopService() {
        return shopService;
    }

    public SpawnerRemover remover() {
        return remover;
    }

    public Feedback feedback() {
        return feedback;
    }
}
