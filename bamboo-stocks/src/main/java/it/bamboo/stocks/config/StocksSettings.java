package it.bamboo.stocks.config;

import it.bamboo.core.util.SoundEffect;
import it.bamboo.stocks.market.PriceHistory;
import it.bamboo.stocks.market.StockSpec;
import org.bukkit.configuration.ConfigurationSection;

import java.time.DateTimeException;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** config.yml and stocks.yml, read once per (re)load. Invalid values are logged and replaced by defaults. */
public final class StocksSettings {

    /**
     * @param perDay         news per company per day, on average
     * @param minMove        smallest move of a news (0.03 = 3%)
     * @param maxMove        largest move
     * @param broadcastAbove news moving a price at least this much are announced to everyone (negative = never)
     */
    public record News(double perDay, double minMove, double maxMove, double broadcastAbove, List<String> good, List<String> bad) {
    }

    /** A chart length: {@code column} ms per column. */
    public record Timeframe(String name, long column) {
    }

    private static final Pattern TICKER = Pattern.compile("[A-Z0-9]{1,8}");
    private static final Pattern DURATION = Pattern.compile("(\\d+)\\s*([smhdw])");

    static final List<Timeframe> DEFAULT_TIMEFRAMES = List.of(
            new Timeframe("1 hour", 7 * PriceHistory.MINUTE), new Timeframe("6 hours", 40 * PriceHistory.MINUTE),
            new Timeframe("1 day", 160 * PriceHistory.MINUTE), new Timeframe("1 week", 19 * PriceHistory.HOUR),
            new Timeframe("1 month", 80 * PriceHistory.HOUR), new Timeframe("1 year", 41 * PriceHistory.DAY));

    static final List<String> DEFAULT_GOOD = List.of("{company} reports record profits");
    static final List<String> DEFAULT_BAD = List.of("{company} misses its targets");

    private final boolean autoReload;
    private final String currency;
    private final int tickSeconds;
    private final int offlineDays;
    private final int listingDays;
    private final double fee;
    private final long maxShares;
    private final News news;
    private final List<Timeframe> timeframes;
    private final int defaultTimeframe;
    private final ZoneId zone;
    private final Map<String, SoundEffect> sounds;
    private final Map<String, StockSpec> stocks;

    private StocksSettings(ConfigurationSection c, ConfigurationSection stocksFile, Logger log) {
        autoReload = c.getBoolean("auto-reload", true);
        currency = c.getString("currency", "vault").trim().toLowerCase(Locale.ROOT);
        tickSeconds = clamp(log, "market.tick-seconds", c.getInt("market.tick-seconds", 20), 5, 600);
        offlineDays = clamp(log, "market.offline-days", c.getInt("market.offline-days", 7), 0, 30);
        listingDays = clamp(log, "market.listing-history-days", c.getInt("market.listing-history-days", 7), 0, 30);
        fee = clamp(log, "trading.fee-percent", c.getDouble("trading.fee-percent", 1.0), 0, 50) / 100.0;
        maxShares = Math.max(1, c.getLong("trading.max-shares", 10_000));

        double perDay = clamp(log, "news.per-day", c.getDouble("news.per-day", 0.3), 0, 100);
        double min = clamp(log, "news.min-move", c.getDouble("news.min-move", 0.03), 0, 0.9);
        double max = clamp(log, "news.max-move", c.getDouble("news.max-move", 0.08), 0, 0.9);
        if (max < min) {
            log.warning("config.yml news.max-move is below news.min-move; using " + min + " for both.");
            max = min;
        }
        news = new News(perDay, min, max, c.getDouble("news.broadcast-above", 0.05),
                lines(c, "news.good", DEFAULT_GOOD), lines(c, "news.bad", DEFAULT_BAD));

        timeframes = parseTimeframes(c.getMapList("chart.timeframes"), log);
        String def = c.getString("chart.default", "1 day");
        int index = 0;
        for (int i = 0; i < timeframes.size(); i++) if (timeframes.get(i).name().equalsIgnoreCase(def)) index = i;
        defaultTimeframe = index;

        ZoneId z = ZoneId.systemDefault();
        String tz = c.getString("chart.time-zone", "");
        if (tz != null && !tz.isBlank()) {
            try {
                z = ZoneId.of(tz.trim());
            } catch (DateTimeException e) {
                log.warning("config.yml chart.time-zone '" + tz + "' is not a time zone (e.g. Europe/Rome); using the server's.");
            }
        }
        zone = z;

        Map<String, SoundEffect> s = new HashMap<>();
        ConfigurationSection snd = c.getConfigurationSection("sounds");
        if (snd != null) for (String k : snd.getKeys(false)) s.put(k, SoundEffect.parse(snd.getString(k, "")));
        sounds = s;

        stocks = parseStocks(stocksFile.getConfigurationSection("stocks"), log);
    }

    public static StocksSettings load(ConfigurationSection config, ConfigurationSection stocksFile, Logger log) {
        return new StocksSettings(config, stocksFile, log);
    }

    // ------------------------------------------------------------------ parsing

    private static Map<String, StockSpec> parseStocks(ConfigurationSection root, Logger log) {
        Map<String, StockSpec> out = new LinkedHashMap<>();
        if (root == null) {
            log.warning("stocks.yml has no 'stocks' section: the market is empty.");
            return out;
        }
        for (String key : root.getKeys(false)) {
            ConfigurationSection s = root.getConfigurationSection(key);
            String id = key.trim().toUpperCase(Locale.ROOT);
            if (s == null || !TICKER.matcher(id).matches()) {
                log.warning("stocks.yml: '" + key + "' skipped: a ticker is 1 to 8 letters or digits, with its settings below it.");
                continue;
            }
            if (out.containsKey(id)) {
                log.warning("stocks.yml: '" + key + "' is listed twice; the second one is skipped.");
                continue;
            }
            double price = s.getDouble("price", 100);
            if (!(price > 0)) {
                log.warning("stocks.yml " + id + ".price must be above 0; using 100.");
                price = 100;
            }
            double vol = clamp(log, "stocks.yml " + id + ".volatility", s.getDouble("volatility", 3), 0, 50) / 100.0;
            double drift = clamp(log, "stocks.yml " + id + ".drift", s.getDouble("drift", 0), -90, 1000) / 100.0;
            out.put(id, new StockSpec(id, s.getString("name", id), s.getString("icon", "PAPER"),
                    s.getStringList("description"), price, vol, drift, s.getBoolean("enabled", true),
                    s.getStringList("news-good"), s.getStringList("news-bad")));
        }
        return out;
    }

    static List<Timeframe> parseTimeframes(List<Map<?, ?>> raw, Logger log) {
        List<Timeframe> out = new ArrayList<>();
        for (Map<?, ?> m : raw) {
            Object name = m.get("name"), column = m.get("column");
            long ms = column == null ? -1 : parseDuration(String.valueOf(column));
            if (name == null || ms < PriceHistory.MINUTE || ms % PriceHistory.MINUTE != 0) {
                log.warning("config.yml chart.timeframes: " + m + " skipped (column must be whole minutes, e.g. 7m, 19h, 41d).");
                continue;
            }
            out.add(new Timeframe(String.valueOf(name), ms));
        }
        return out.isEmpty() ? DEFAULT_TIMEFRAMES : List.copyOf(out);
    }

    /** {@code "7m"}, {@code "19h"}, {@code "1d 12h"}: milliseconds, or -1. */
    public static long parseDuration(String text) {
        if (text == null) return -1;
        String t = text.trim().toLowerCase(Locale.ROOT);
        Matcher m = DURATION.matcher(t);
        long total = 0;
        int pos = 0;
        try {
            while (pos < t.length()) {
                if (Character.isWhitespace(t.charAt(pos))) {
                    pos++;
                    continue;
                }
                if (!m.find(pos) || m.start() != pos) return -1;
                total = Math.addExact(total, Math.multiplyExact(Long.parseLong(m.group(1)), switch (m.group(2)) {
                    case "s" -> 1000L;
                    case "m" -> PriceHistory.MINUTE;
                    case "h" -> PriceHistory.HOUR;
                    case "d" -> PriceHistory.DAY;
                    default -> 7 * PriceHistory.DAY;
                }));
                pos = m.end();
            }
        } catch (ArithmeticException | NumberFormatException e) {
            return -1;
        }
        return total > 0 ? total : -1;
    }

    private static List<String> lines(ConfigurationSection c, String path, List<String> def) {
        List<String> l = c.getStringList(path);
        return l.isEmpty() ? def : List.copyOf(l);
    }

    private static int clamp(Logger log, String path, int v, int min, int max) {
        if (v < min || v > max) {
            int fixed = Math.max(min, Math.min(max, v));
            log.warning(path + " = " + v + " is out of range (" + min + "-" + max + "); using " + fixed + ".");
            return fixed;
        }
        return v;
    }

    private static double clamp(Logger log, String path, double v, double min, double max) {
        if (!Double.isFinite(v) || v < min || v > max) {
            double fixed = Double.isFinite(v) ? Math.max(min, Math.min(max, v)) : min;
            log.warning(path + " = " + v + " is out of range (" + min + "-" + max + "); using " + fixed + ".");
            return fixed;
        }
        return v;
    }

    // ------------------------------------------------------------------ accessors

    public boolean autoReload() {
        return autoReload;
    }

    public String currency() {
        return currency;
    }

    public int tickSeconds() {
        return tickSeconds;
    }

    public int offlineDays() {
        return offlineDays;
    }

    /** Days of history made up for a company the first time it is listed (so its charts aren't empty). */
    public int listingDays() {
        return listingDays;
    }

    /** Fee on every trade, as a share of its value (0.01 = 1%). */
    public double fee() {
        return fee;
    }

    public long maxShares() {
        return maxShares;
    }

    public News news() {
        return news;
    }

    public List<Timeframe> timeframes() {
        return timeframes;
    }

    public int defaultTimeframe() {
        return defaultTimeframe;
    }

    public ZoneId zone() {
        return zone;
    }

    public SoundEffect sound(String key) {
        return sounds.getOrDefault(key, SoundEffect.NONE);
    }

    /** Every company in stocks.yml (also those not traded), in file order. */
    public Map<String, StockSpec> stocks() {
        return Collections.unmodifiableMap(stocks);
    }
}
