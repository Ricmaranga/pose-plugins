package it.bamboo.casino;

import it.bamboo.casino.coinflip.CoinflipService;
import it.bamboo.casino.command.CasinoCommand;
import it.bamboo.casino.config.CasinoSettings;
import it.bamboo.casino.config.GameSettings;
import it.bamboo.casino.config.MachineStore;
import it.bamboo.casino.engine.cards.PlayerShoe;
import it.bamboo.casino.link.LinkStore;
import it.bamboo.casino.listener.PlayerListener;
import it.bamboo.casino.live.LiveService;
import it.bamboo.casino.money.Bank;
import it.bamboo.casino.money.Ledger;
import it.bamboo.casino.session.Animator;
import it.bamboo.casino.session.SessionManager;
import it.bamboo.casino.stats.JackpotStore;
import it.bamboo.casino.stats.StatsStore;
import it.bamboo.core.plugin.BambooPlugin;
import org.bukkit.entity.Player;

import java.io.File;
import java.security.SecureRandom;
import java.util.HashMap;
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

    private final RandomGenerator rng = new SecureRandom();
    private final Map<UUID, Map<String, Double>> lastBets = new HashMap<>();
    private final Map<UUID, PlayerShoe> shoes = new HashMap<>();

    private CasinoSettings settings;
    private MachineStore machines;
    private Ledger ledger;
    private Bank bank;
    private StatsStore stats;
    private JackpotStore jackpots;
    private Animator animator;
    private SessionManager sessions;
    private CoinflipService coinflips;
    private LiveService live;
    private LinkStore links;

    @Override
    protected int requiredCoreApi() {
        return 4; // shared gui.yml, reload, GUI helpers and SoundEffect
    }

    @Override
    protected String startupSummary() {
        int games = 0, all = Game.values().length;
        for (Game g : Game.values()) if (settings.game(g).enabled()) games++;
        String text = games == all ? all + " games" : games + " of " + all + " games";
        if (settings.game(Game.SLOTS).enabled()) {
            int n = machines.ids().size();
            text += ", " + n + (n == 1 ? " slot machine" : " slot machines");
        }
        return text;
    }

    @Override
    protected String adminPermission() {
        return ADMIN_PERMISSION;
    }

    @Override
    protected String[] configIgnoredPrefixes() {
        // Sections whose entries admins add and delete themselves.
        return new String[]{"games.wheel.segments", "games.plinko.boards"};
    }

    @Override
    protected void onBambooEnable() throws Exception {
        settings = CasinoSettings.load(getConfig(), getLogger());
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
        live = new LiveService(this);
        links = new LinkStore(this);

        getServer().getPluginManager().registerEvents(new PlayerListener(this), this);
        new CasinoCommand(this).register();

        setAutoReload(settings.autoReload());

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
        // Rounds first (they pay), the live tables (bets waiting are refunded, a round being played pays), then
        // whatever still animates, then the coinflips nobody accepted (refunded).
        if (sessions != null) sessions.endAll();
        if (live != null) live.shutdown();
        if (animator != null) animator.finishAll();
        if (coinflips != null) coinflips.shutdown();
        if (jackpots != null) jackpots.saveNow();
        if (ledger != null) ledger.saveNow();
        if (stats != null) stats.close();
    }

    /**
     * {@link #reloadAll()} already reloaded config.yml, gui.yml and messages.yml; slots.yml and links are ours.
     * Rounds in progress keep the rules they started with.
     */
    @Override
    protected void onReload() {
        settings = CasinoSettings.load(getConfig(), getLogger());
        machines.reload();
        links.reload();
        stats.setSummaryCurrency(settings.leaderboardCurrency());
        for (Player p : getServer().getOnlinePlayers()) stats.load(p.getUniqueId());
        setAutoReload(settings.autoReload());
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

    /** The player's blackjack shoe, which carries over between their rounds until they log out. */
    public PlayerShoe shoe(UUID player) {
        return shoes.computeIfAbsent(player, k -> new PlayerShoe());
    }

    public void forget(UUID player) {
        lastBets.remove(player);
        shoes.remove(player);
        stats.forget(player);
    }

    // ------------------------------------------------------------------ accessors

    public RandomGenerator rng() {
        return rng;
    }

    public CasinoSettings settings() {
        return settings;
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

    public LiveService live() {
        return live;
    }

    public LinkStore links() {
        return links;
    }
}
