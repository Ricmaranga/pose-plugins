package it.bamboo.casino.config;

import it.bamboo.casino.Game;
import it.bamboo.casino.engine.blackjack.BlackjackRules;
import it.bamboo.casino.engine.plinko.PlinkoBoard;
import it.bamboo.casino.engine.roulette.Roulette;
import it.bamboo.casino.engine.wheel.WheelLayout;
import it.bamboo.core.util.SoundEffect;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Logger;

/** {@code config.yml}, parsed once per (re)load so menus never read the file. */
public final class CasinoSettings {

    /** Cells around the edge of a 6-row menu: the wheel. */
    public static final int WHEEL_CELLS = 26;

    public record Broadcast(boolean enabled, double minMultiplier, double minAmount) {
    }

    public record Baccarat(int decks, double bankerPays, double tiePays, boolean tiePushes) {
    }

    public record Crash(double houseEdge, double maxMultiplier, double speed) {
    }

    public record Coinflip(double tax, int maxOpen, int expireMinutes, double announceMin) {
    }

    private final boolean autoReload;
    private final Map<Game, GameSettings> games = new EnumMap<>(Game.class);
    private final GameSettings defaults;
    private final int decisionTimeoutSeconds;
    private final Broadcast broadcast;
    private final String leaderboardCurrency;
    private final BlackjackRules blackjack;
    private final Roulette roulette;
    private final Baccarat baccarat;
    private final Crash crash;
    private final WheelLayout wheel;
    private final Map<String, PlinkoBoard> plinko;
    private final Coinflip coinflip;
    private final Map<String, SoundEffect> sounds = new LinkedHashMap<>();

    private CasinoSettings(FileConfiguration c, Logger log) {
        autoReload = c.getBoolean("auto-reload", true);
        defaults = GameSettings.from(c.getConfigurationSection("defaults"), GameSettings.FALLBACK);
        for (Game g : Game.values()) games.put(g, GameSettings.from(c.getConfigurationSection("games." + g.id()), defaults));
        decisionTimeoutSeconds = Math.max(10, c.getInt("decision-timeout-seconds", 60));
        broadcast = new Broadcast(c.getBoolean("broadcast.enabled", true),
                Math.max(1, c.getDouble("broadcast.min-multiplier", 10)), Math.max(0, c.getDouble("broadcast.min-amount", 0)));
        leaderboardCurrency = c.getString("leaderboard-currency", defaults.currency());

        ConfigurationSection bj = section(c, "games.blackjack");
        blackjack = new BlackjackRules(bj.getInt("decks", 6), bj.getBoolean("dealer-hits-soft-17", false),
                bj.getDouble("blackjack-pays", 1.5), bj.getBoolean("dealer-peeks", true), bj.getBoolean("double", true),
                bj.getBoolean("double-after-split", true), bj.getBoolean("split", true) ? 2 : 1,
                bj.getBoolean("split-aces-one-card", true), bj.getBoolean("surrender", false));
        roulette = Roulette.parse(c.getString("games.roulette.type", "european"));
        ConfigurationSection bc = section(c, "games.baccarat");
        baccarat = new Baccarat(Math.max(1, Math.min(8, bc.getInt("decks", 8))), Math.max(0, bc.getDouble("banker-pays", 0.95)),
                Math.max(0, bc.getDouble("tie-pays", 8)), bc.getBoolean("tie-pushes", true));
        ConfigurationSection cr = section(c, "games.crash");
        crash = new Crash(Math.max(0, Math.min(0.5, cr.getDouble("house-edge", 0.03))),
                Math.max(1.1, cr.getDouble("max-multiplier", 100)), Math.max(0.01, Math.min(1, cr.getDouble("speed", 0.07))));
        ConfigurationSection cf = section(c, "games.coinflip");
        coinflip = new Coinflip(Math.max(0, Math.min(0.5, cf.getDouble("tax", 0.05))), Math.max(1, cf.getInt("max-open-per-player", 3)),
                Math.max(1, cf.getInt("expire-minutes", 30)), Math.max(0, cf.getDouble("announce-min", 10_000)));

        WheelLayout w;
        try {
            w = parseWheel(section(c, "games.wheel"));
        } catch (IllegalArgumentException e) {
            log.warning("config.yml games.wheel: " + e.getMessage() + ". Using the default wheel.");
            w = defaultWheel();
        }
        wheel = w;
        Map<String, PlinkoBoard> boards = parsePlinko(c.getConfigurationSection("games.plinko.boards"), log);
        plinko = boards.isEmpty() ? Map.of("normal", defaultPlinko()) : boards;

        ConfigurationSection s = c.getConfigurationSection("sounds");
        if (s != null) for (String key : s.getKeys(false)) sounds.put(key, SoundEffect.parse(s.getString(key)));
    }

    public static CasinoSettings load(FileConfiguration config, Logger log) {
        return new CasinoSettings(config, log);
    }

    private static ConfigurationSection section(ConfigurationSection c, String path) {
        ConfigurationSection s = c.getConfigurationSection(path);
        return s != null ? s : c.createSection(path);
    }

    // ------------------------------------------------------------------ wheel and plinko (static: unit tested)

    /**
     * <pre>
     * segments:
     *   lose: {multiplier: 0, material: GRAY_CONCRETE, name: "&7Lose"}
     * layout: [lose, x2, ...]   # clockwise from the top-left corner, repeated to fill 26 cells
     * </pre>
     */
    public static WheelLayout parseWheel(ConfigurationSection s) {
        ConfigurationSection segs = s.getConfigurationSection("segments");
        if (segs == null || segs.getKeys(false).isEmpty()) throw new IllegalArgumentException("no segments");
        Map<String, WheelLayout.Segment> byId = new LinkedHashMap<>();
        for (String id : segs.getKeys(false)) {
            ConfigurationSection y = segs.getConfigurationSection(id);
            if (y == null) continue;
            double m = y.getDouble("multiplier", 0);
            if (m < 0 || !Double.isFinite(m)) throw new IllegalArgumentException("segment " + id + " has a negative multiplier");
            byId.put(id.toLowerCase(Locale.ROOT), new WheelLayout.Segment(id.toLowerCase(Locale.ROOT), m,
                    y.getString("material", "WHITE_CONCRETE"), y.getString("name", id)));
        }
        List<WheelLayout.Segment> pattern = new ArrayList<>();
        for (String id : s.getStringList("layout")) {
            WheelLayout.Segment seg = byId.get(id.trim().toLowerCase(Locale.ROOT));
            if (seg == null) throw new IllegalArgumentException("layout names an unknown segment '" + id + "'");
            pattern.add(seg);
        }
        if (pattern.isEmpty()) pattern.addAll(byId.values());
        return new WheelLayout(pattern, WHEEL_CELLS);
    }

    static WheelLayout defaultWheel() {
        return new WheelLayout(List.of(new WheelLayout.Segment("lose", 0, "GRAY_CONCRETE", "&7Lose"),
                new WheelLayout.Segment("x2", 2, "LIME_CONCRETE", "&a2x")), WHEEL_CELLS);
    }

    /** <pre>boards: {low: {name: "&aLow risk", multipliers: [9 numbers], weights: [9 numbers]}}</pre> */
    public static Map<String, PlinkoBoard> parsePlinko(ConfigurationSection s, Logger log) {
        Map<String, PlinkoBoard> out = new LinkedHashMap<>();
        if (s == null) return out;
        for (String id : s.getKeys(false)) {
            ConfigurationSection b = s.getConfigurationSection(id);
            if (b == null) continue;
            try {
                out.put(id.toLowerCase(Locale.ROOT), new PlinkoBoard(id.toLowerCase(Locale.ROOT), b.getString("name", id),
                        numbers(b.getList("multipliers", List.of())), numbers(b.getList("weights", List.of()))));
            } catch (IllegalArgumentException e) {
                if (log != null) log.warning("config.yml games.plinko.boards." + id + ": " + e.getMessage() + ". Board skipped.");
            }
        }
        return out;
    }

    static PlinkoBoard defaultPlinko() {
        return new PlinkoBoard("normal", "&eNormal", new double[]{5.6, 2.1, 1.1, 1, 0.4, 1, 1.1, 2.1, 5.6},
                new double[]{1, 8, 28, 56, 70, 56, 28, 8, 1});
    }

    private static double[] numbers(List<?> list) {
        double[] out = new double[list.size()];
        for (int i = 0; i < list.size(); i++) {
            Object o = list.get(i);
            if (o instanceof Number n) out[i] = n.doubleValue();
            else throw new IllegalArgumentException("'" + o + "' is not a number");
        }
        return out;
    }

    // ------------------------------------------------------------------ accessors

    public boolean autoReload() {
        return autoReload;
    }

    public GameSettings game(Game game) {
        return games.get(game);
    }

    public GameSettings defaults() {
        return defaults;
    }

    public int decisionTimeoutSeconds() {
        return decisionTimeoutSeconds;
    }

    public Broadcast broadcast() {
        return broadcast;
    }

    public String leaderboardCurrency() {
        return leaderboardCurrency;
    }

    public BlackjackRules blackjack() {
        return blackjack;
    }

    public Roulette roulette() {
        return roulette;
    }

    public Baccarat baccarat() {
        return baccarat;
    }

    public Crash crash() {
        return crash;
    }

    public WheelLayout wheel() {
        return wheel;
    }

    public Map<String, PlinkoBoard> plinko() {
        return plinko;
    }

    public Coinflip coinflip() {
        return coinflip;
    }

    /** The sound for an event ({@code win}, {@code tick}, ...), silent if not configured. */
    public SoundEffect sound(String event) {
        return sounds.getOrDefault(event, SoundEffect.NONE);
    }
}
