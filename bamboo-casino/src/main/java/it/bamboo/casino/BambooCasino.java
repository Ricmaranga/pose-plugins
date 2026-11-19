package it.bamboo.casino;

import it.bamboo.casino.coinflip.CoinflipService;
import it.bamboo.casino.command.CasinoCommand;
import it.bamboo.casino.config.CasinoSettings;
import it.bamboo.casino.config.GameSettings;
import it.bamboo.casino.config.GuiConfig;
import it.bamboo.casino.config.MachineStore;
import it.bamboo.casino.link.LinkStore;
import it.bamboo.casino.listener.PlayerListener;
import it.bamboo.casino.money.Bank;
import it.bamboo.casino.money.Ledger;
import it.bamboo.casino.session.Animator;
import it.bamboo.casino.session.SessionManager;
import it.bamboo.casino.stats.JackpotStore;
import it.bamboo.casino.stats.StatsStore;
import it.bamboo.core.config.ConfigUpdater;
import it.bamboo.core.config.FileWatcher;
import it.bamboo.core.plugin.BambooPlugin;
import org.bukkit.entity.Player;

import java.io.File;
import java.security.SecureRandom;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.random.RandomGenerator;

/**
 * bbCasino: casino games played in animated menus. Every bet goes through {@link Bank} (limits, the crash-safe
 * {@link Ledger}, stats); every animation runs on the shared {@link Animator}; a player has at most one round in
 * progress ({@link SessionManager}).
 */
public final class BambooCasino extends BambooPlugin {

    public static final String USE_PERMISSION = "bbcasino.use";
    public static final String ADMIN_PERMISSION = "bbcasino.admin";
    private static final long AUTO_RELOAD_CHECK_TICKS = 40L;

    private final RandomGenerator rng = new SecureRandom();
    private final Map<UUID, Map<String, Double>> lastBets = new HashMap<>();

    private CasinoSettings settings;
    private GuiConfig gui;
    private MachineStore machines;
    private Ledger ledger;
    private Bank bank;
    private StatsStore stats;
    private JackpotStore jackpots;
    private Animator animator;
    private SessionManager sessions;
    private CoinflipService coinflips;
    private LinkStore links;
    private FileWatcher fileWatcher;

    @Override
    protected int requiredCoreApi() {
        return 2; // FileWatcher
    }

    @Override
    protected String[] configIgnoredPrefixes() {
        // Sections whose entries admins add and delete themselves.
        return new String[]{"games.wheel.segments", "games.plinko.boards"};
    }

    @Override
    protected void onBambooEnable() throws Exception {
        settings = CasinoSettings.load(getConfig(), getLogger());
        gui = new GuiConfig(this);
        machines = new MachineStore(this, () -> settings.game(Game.SLOTS));
        ledger = new Ledger(this);
        bank = new Bank(this, ledger);
        stats = new StatsStore(this, new File(getDataFolder(), "stats.db"), settings.leaderboardCurrency());
        jackpots = new JackpotStore(this);
        jackpots.start(tasks());
        animator = new Animator(this);
        sessions = new SessionManager(this);
        coinflips = new CoinflipService(this);
        coinflips.start();
        links = new LinkStore(this);

        getServer().getPluginManager().registerEvents(new PlayerListener(this), this);
        new CasinoCommand(this).register();

        fileWatcher = new FileWatcher(this, this::onFilesEdited, this::onFileInvalid);
        fileWatcher.setEnabled(settings.autoReload(), AUTO_RELOAD_CHECK_TICKS);

        // /reload or a late enable: players already online.
        for (Player p : getServer().getOnlinePlayers()) {
            stats.load(p.getUniqueId());
            bank.payOwed(p);
        }
        if (ledger.recovered() > 0) {
            getLogger().warning(ledger.recovered() + " round(s) were interrupted by the last shutdown; their bets are refunded when the players join.");
        }
    }

    @Override
    protected void onBambooDisable() {
        if (fileWatcher != null) fileWatcher.setEnabled(false, 0);
        // Rounds first (they pay), then whatever still animates, then the coinflips nobody accepted (refunded).
        if (sessions != null) sessions.endAll();
        if (animator != null) animator.finishAll();
        if (coinflips != null) coinflips.shutdown();
        if (jackpots != null) jackpots.saveNow();
        if (ledger != null) ledger.saveNow();
        if (stats != null) stats.close();
    }

    /** Reloads config.yml, gui.yml, messages.yml and slots.yml. Rounds in progress keep the rules they started with. */
    public void reloadAll() {
        ConfigUpdater.update(this, "config.yml", configIgnoredPrefixes());
        reloadConfig();
        settings = CasinoSettings.load(getConfig(), getLogger());
        messages().reload();
        gui.reload();
        machines.reload();
        links.reload();
        stats.setSummaryCurrency(settings.leaderboardCurrency());
        for (Player p : getServer().getOnlinePlayers()) stats.load(p.getUniqueId());
        if (fileWatcher != null) {
            fileWatcher.setEnabled(settings.autoReload(), AUTO_RELOAD_CHECK_TICKS);
            fileWatcher.rebaseline();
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

    // ------------------------------------------------------------------ helpers

    /** Player-facing name of a stats table: a game name from messages.yml, or a slot machine's name. */
    public String tableName(String table) {
        if (table.startsWith("slots:")) {
            MachineStore.Machine m = machines.get(table.substring(6));
            return m == null ? table.substring(6) : m.name();
        }
        return messages().raw("games." + table, table);
    }

    /** The bet a player last used at a table (kept until restart), inside the table's limits. */
    public double lastBet(Player player, String table, GameSettings settings) {
        Map<String, Double> m = lastBets.get(player.getUniqueId());
        Double v = m == null ? null : m.get(table);
        return settings.clamp(v == null ? settings.minBet() : v);
    }

    public void rememberBet(Player player, String table, double amount) {
        lastBets.computeIfAbsent(player.getUniqueId(), k -> new HashMap<>()).put(table, amount);
    }

    public void forget(UUID player) {
        lastBets.remove(player);
        stats.forget(player);
    }

    // ------------------------------------------------------------------ accessors

    public RandomGenerator rng() {
        return rng;
    }

    public CasinoSettings settings() {
        return settings;
    }

    public GuiConfig gui() {
        return gui;
    }

    public MachineStore machines() {
        return machines;
    }

    public Bank bank() {
        return bank;
    }

    public StatsStore stats() {
        return stats;
    }

    public JackpotStore jackpots() {
        return jackpots;
    }

    public Animator animator() {
        return animator;
    }

    public SessionManager sessions() {
        return sessions;
    }

    public CoinflipService coinflips() {
        return coinflips;
    }

    public LinkStore links() {
        return links;
    }
}
