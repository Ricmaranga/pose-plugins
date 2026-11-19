package it.bamboo.casino.stats;

import it.bamboo.core.storage.SqlDatabase;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

/**
 * {@code stats.db}: one row per player, table (game or slot machine) and currency. Writes are fire-and-forget on the
 * database thread; online players' totals are also kept in memory for the lobby.
 */
public final class StatsStore {

    public enum Board {
        PROFIT("SUM(won - wagered)"), WAGERED("SUM(wagered)"), BIGGEST("MAX(biggest)");

        private final String sql;

        Board(String sql) {
            this.sql = sql;
        }

        public static Board parse(String s) {
            if (s == null) return PROFIT;
            for (Board b : values()) if (b.name().equalsIgnoreCase(s.trim())) return b;
            return switch (s.trim().toLowerCase(Locale.ROOT)) {
                case "wins", "net", "winnings" -> PROFIT;
                case "bets", "volume" -> WAGERED;
                case "big", "biggest-win", "max" -> BIGGEST;
                default -> null;
            };
        }
    }

    /** One row of a player's stats. */
    public record Row(String table, String currency, long plays, long wins, double wagered, double won, double biggest) {
        public double profit() {
            return won - wagered;
        }
    }

    /** Totals in one currency, for the lobby. */
    public record Summary(long plays, long wins, double wagered, double won, double biggest) {
        public static final Summary EMPTY = new Summary(0, 0, 0, 0, 0);

        Summary plus(double bet, double paid) {
            return new Summary(plays + 1, wins + (paid > bet ? 1 : 0), wagered + bet, won + paid, Math.max(biggest, paid));
        }

        public double profit() {
            return won - wagered;
        }
    }

    public record Entry(String name, double value) {
    }

    private final Plugin plugin;
    private final SqlDatabase db;
    private final Map<UUID, Summary> cache = new ConcurrentHashMap<>();
    private volatile String summaryCurrency;

    public StatsStore(Plugin plugin, File file, String summaryCurrency) throws SQLException {
        this.plugin = plugin;
        this.summaryCurrency = summaryCurrency;
        this.db = new SqlDatabase(plugin, file);
        db.sync(c -> {
            try (Statement s = c.createStatement()) {
                s.execute("CREATE TABLE IF NOT EXISTS casino_stats (uuid TEXT NOT NULL, name TEXT NOT NULL, game TEXT NOT NULL,"
                        + " currency TEXT NOT NULL, plays INTEGER NOT NULL DEFAULT 0, wins INTEGER NOT NULL DEFAULT 0,"
                        + " wagered REAL NOT NULL DEFAULT 0, won REAL NOT NULL DEFAULT 0, biggest REAL NOT NULL DEFAULT 0,"
                        + " PRIMARY KEY (uuid, game, currency))");
                s.execute("CREATE INDEX IF NOT EXISTS casino_stats_currency ON casino_stats (currency)");
            }
            return null;
        });
    }

    public void setSummaryCurrency(String currency) {
        if (!currency.equalsIgnoreCase(summaryCurrency)) cache.clear();
        this.summaryCurrency = currency;
    }

    /** Adds one finished round. */
    public void record(UUID player, String name, String table, String currency, double bet, double paid) {
        if (currency.equalsIgnoreCase(summaryCurrency)) cache.computeIfPresent(player, (k, s) -> s.plus(bet, paid));
        String id = player.toString();
        int win = paid > bet ? 1 : 0;
        db.execute(c -> {
            try (PreparedStatement ps = c.prepareStatement("INSERT INTO casino_stats (uuid, name, game, currency, plays, wins, wagered, won, biggest)"
                    + " VALUES (?, ?, ?, ?, 1, ?, ?, ?, ?) ON CONFLICT (uuid, game, currency) DO UPDATE SET name = excluded.name,"
                    + " plays = plays + 1, wins = wins + excluded.wins, wagered = wagered + excluded.wagered,"
                    + " won = won + excluded.won, biggest = MAX(biggest, excluded.biggest)")) {
                ps.setString(1, id);
                ps.setString(2, name);
                ps.setString(3, table);
                ps.setString(4, currency);
                ps.setInt(5, win);
                ps.setDouble(6, bet);
                ps.setDouble(7, paid);
                ps.setDouble(8, paid);
                ps.executeUpdate();
            }
        });
    }

    /** Loads an online player's lobby totals in the background. */
    public void load(UUID player) {
        String currency = summaryCurrency;
        db.async(c -> {
            try (PreparedStatement ps = c.prepareStatement("SELECT SUM(plays), SUM(wins), SUM(wagered), SUM(won), MAX(biggest)"
                    + " FROM casino_stats WHERE uuid = ? AND currency = ?")) {
                ps.setString(1, player.toString());
                ps.setString(2, currency);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) return Summary.EMPTY;
                    return new Summary(rs.getLong(1), rs.getLong(2), rs.getDouble(3), rs.getDouble(4), rs.getDouble(5));
                }
            }
        }).whenComplete((s, err) -> {
            if (err != null) plugin.getLogger().log(Level.WARNING, "Could not load casino stats", err);
            else cache.put(player, s);
        });
    }

    public void forget(UUID player) {
        cache.remove(player);
    }

    /** Lobby totals (zeros until the background load is done). */
    public Summary summary(UUID player) {
        return cache.getOrDefault(player, Summary.EMPTY);
    }

    public CompletableFuture<List<Row>> rows(UUID player) {
        return db.async(c -> {
            List<Row> out = new ArrayList<>();
            try (PreparedStatement ps = c.prepareStatement("SELECT game, currency, plays, wins, wagered, won, biggest FROM casino_stats"
                    + " WHERE uuid = ? ORDER BY plays DESC")) {
                ps.setString(1, player.toString());
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) out.add(read(rs));
                }
            }
            return out;
        });
    }

    public CompletableFuture<List<Entry>> top(Board board, String currency, int limit) {
        return db.async(c -> {
            List<Entry> out = new ArrayList<>();
            try (PreparedStatement ps = c.prepareStatement("SELECT MAX(name), " + board.sql + " AS v FROM casino_stats"
                    + " WHERE currency = ? GROUP BY uuid ORDER BY v DESC LIMIT ?")) {
                ps.setString(1, currency);
                ps.setInt(2, limit);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) out.add(new Entry(rs.getString(1), rs.getDouble(2)));
                }
            }
            return out;
        });
    }

    /** Per table and currency: plays, wagered, paid back (the house view, for /casino house). */
    public CompletableFuture<List<Row>> house() {
        return db.async(c -> {
            List<Row> out = new ArrayList<>();
            try (Statement s = c.createStatement();
                 ResultSet rs = s.executeQuery("SELECT game, currency, SUM(plays), SUM(wins), SUM(wagered), SUM(won), MAX(biggest)"
                         + " FROM casino_stats GROUP BY game, currency ORDER BY SUM(wagered) DESC")) {
                while (rs.next()) out.add(read(rs));
            }
            return out;
        });
    }

    private static Row read(ResultSet rs) throws SQLException {
        return new Row(rs.getString(1), rs.getString(2), rs.getLong(3), rs.getLong(4), rs.getDouble(5), rs.getDouble(6), rs.getDouble(7));
    }

    public void close() {
        db.close();
    }
}
