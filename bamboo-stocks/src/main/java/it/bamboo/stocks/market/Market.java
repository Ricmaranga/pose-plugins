package it.bamboo.stocks.market;

import it.bamboo.core.storage.AsyncWriter;
import it.bamboo.core.text.Text;
import it.bamboo.stocks.BambooStocks;
import it.bamboo.stocks.Format;
import it.bamboo.stocks.config.StocksSettings;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.random.RandomGenerator;

/**
 * Every company of stocks.yml and the clock that moves their prices. Each tick moves every traded stock by a random
 * step for the time since its last move; at start-up the time the server was off is played through minute by minute
 * (up to {@code market.offline-days}), and a company listed for the first time gets {@code listing-history-days} of
 * made-up past so its charts aren't empty. Main thread only; files are written on one background thread, in order.
 * <p>
 * Files: {@code data/market.yml} (prices, news; every tick) and {@code data/history/<TICKER>.csv} (charts; every
 * five minutes and on shutdown).
 */
public final class Market {

    /** Step of the catch-up after the server was off or hung. */
    private static final long STEP = PriceHistory.MINUTE;
    private static final long HISTORY_SAVE_MS = 5 * PriceHistory.MINUTE;
    private static final double DAY_MS = PriceHistory.DAY;

    private final BambooStocks plugin;
    private final File historyFolder;
    private final File stateFile;
    private final RandomGenerator rng = new SecureRandom();
    private final Map<String, Stock> stocks = new LinkedHashMap<>();
    private final ExecutorService writer = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "bbStocks writer");
        t.setDaemon(true);
        return t;
    });
    private BukkitTask task;
    private int taskPeriod;
    private boolean paused;
    private long lastHistorySave;

    public Market(BambooStocks plugin) {
        this.plugin = plugin;
        File data = new File(plugin.getDataFolder(), "data");
        this.historyFolder = new File(data, "history");
        this.stateFile = new File(data, "market.yml");
    }

    private StocksSettings settings() {
        return plugin.settings();
    }

    // ------------------------------------------------------------------ lifecycle

    public void start() {
        YamlConfiguration state = readState();
        paused = state.getBoolean("paused", false);
        long now = System.currentTimeMillis();
        for (StockSpec spec : settings().stocks().values()) stocks.put(spec.id(), load(spec, state, now));
        lastHistorySave = now;
        saveState();
        schedule();
    }

    /** stocks.yml or config.yml changed: new companies are listed, removed ones leave the market (their files stay). */
    public void reload() {
        long now = System.currentTimeMillis();
        Map<String, StockSpec> specs = settings().stocks();
        YamlConfiguration state = null;
        for (StockSpec spec : specs.values()) {
            Stock s = stocks.get(spec.id());
            if (s == null) {
                if (state == null) state = readState();
                stocks.put(spec.id(), load(spec, state, now));
                continue;
            }
            // A company that comes back to the market starts moving from now.
            if (spec.enabled() && !s.spec().enabled()) s.resetClock(now);
            s.spec(spec);
        }
        stocks.keySet().removeIf(id -> !specs.containsKey(id));
        // Keep stocks.yml's order.
        Map<String, Stock> ordered = new LinkedHashMap<>();
        for (String id : specs.keySet()) ordered.put(id, stocks.get(id));
        stocks.clear();
        stocks.putAll(ordered);
        saveState();
        saveHistory();
        schedule();
    }

    /** Plugin disabling: everything written now. */
    public void stop() {
        if (task != null) task.cancel();
        task = null;
        writer.shutdown();
        try {
            if (!writer.awaitTermination(10, TimeUnit.SECONDS)) plugin.getLogger().warning("Market files took too long to write.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        // After the queue: nothing older can land on top of these.
        String state = stateText();
        AsyncWriter.writeNow(stateFile, state, plugin.getLogger());
        for (Stock s : stocks.values()) AsyncWriter.writeNow(historyFile(s.id()), historyText(s.id(), s.history().snapshot()), plugin.getLogger());
    }

    private void schedule() {
        int period = settings().tickSeconds() * 20;
        if (task != null && period == taskPeriod) return;
        if (task != null) task.cancel();
        taskPeriod = period;
        task = plugin.tasks().timer(this::tick, period, period);
    }

    private Stock load(StockSpec spec, YamlConfiguration state, long now) {
        PriceHistory history = readHistory(spec.id());
        ConfigurationSection saved = state.getConfigurationSection("stocks." + spec.id());
        double price;
        long moved;
        long from;
        if (saved != null && saved.getDouble("price") > 0) {
            price = saved.getDouble("price");
            moved = saved.getLong("moved", now);
            // The server was off: play that time through, up to the limit.
            from = Math.max(moved, now - settings().offlineDays() * PriceHistory.DAY);
        } else if (!history.isEmpty()) {
            price = history.last();
            moved = now;
            from = now;
        } else {
            // First listing: a made-up past, so the charts have something to show.
            price = spec.startPrice();
            moved = now - settings().listingDays() * PriceHistory.DAY;
            from = moved;
        }
        Stock stock = new Stock(spec, history, price, moved);
        if (saved != null) stock.loadNews(readNews(saved));
        if (history.isEmpty()) history.record(moved, price);
        if (!spec.enabled() || paused) {
            stock.resetClock(now);
            return stock;
        }
        stock.resetClock(Math.min(now, from));
        catchUp(stock, now);
        return stock;
    }

    // ------------------------------------------------------------------ moving prices

    private void tick() {
        long now = System.currentTimeMillis();
        if (!paused) {
            for (Stock s : stocks.values()) {
                if (!s.spec().enabled()) continue;
                long gap = now - s.moved();
                if (gap <= 0) continue;
                if (gap > 10 * STEP) catchUp(s, now); // the server hung: don't jump in one go
                else step(s, now, gap / DAY_MS, true);
            }
        }
        saveState();
        if (now - lastHistorySave >= HISTORY_SAVE_MS) saveHistory();
        plugin.refreshMenus();
    }

    private void catchUp(Stock s, long now) {
        long t = s.moved();
        while (now - t > STEP) {
            t += STEP;
            step(s, t, STEP / DAY_MS, false);
        }
        if (now > t) step(s, now, (now - t) / DAY_MS, false);
    }

    /** One random move over {@code days}, maybe with a news. Only live moves announce their news. */
    private void step(Stock s, long time, double days, boolean live) {
        StockSpec spec = s.spec();
        double price = PriceModel.step(s.price(), spec.volatility(), spec.drift(), days, rng);
        StocksSettings.News n = settings().news();
        if (rng.nextDouble() < PriceModel.newsChance(n.perDay(), days)) {
            double move = PriceModel.newsMove(n.minMove(), n.maxMove(), rng);
            price *= 1 + move;
            Stock.News news = new Stock.News(time, headline(s, move > 0), move);
            s.addNews(news);
            if (live) announce(s, news, false);
        }
        s.move(time, price);
    }

    private String headline(Stock s, boolean good) {
        List<String> own = good ? s.spec().goodNews() : s.spec().badNews();
        List<String> pool = own.isEmpty() ? (good ? settings().news().good() : settings().news().bad()) : own;
        return Text.apply(pool.get(rng.nextInt(pool.size())), "company", s.name(), "ticker", s.id());
    }

    private void announce(Stock s, Stock.News n, boolean always) {
        double above = settings().news().broadcastAbove();
        if (!always && (above < 0 || Math.abs(n.move()) + 1e-9 < above)) return;
        String key = n.move() >= 0 ? "news.broadcast-up" : "news.broadcast-down";
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!p.hasPermission(BambooStocks.USE_PERMISSION)) continue;
            plugin.messages().send(p, key, "headline", n.headline(), "ticker", s.id(), "company", s.name(),
                    "change", Format.percent(n.move()), "price", Format.number(s.price()));
            settings().sound(n.move() >= 0 ? "news-up" : "news-down").play(p);
        }
    }

    // ------------------------------------------------------------------ admin

    public void setPrice(Stock s, double price) {
        s.move(System.currentTimeMillis(), price);
        saveState();
        plugin.refreshMenus();
    }

    /** A news made by an admin: moves the price by {@code move} now and is announced to everyone. */
    public Stock.News sendNews(Stock s, double move, String headline) {
        long now = System.currentTimeMillis();
        Stock.News n = new Stock.News(now, headline == null || headline.isBlank() ? headline(s, move >= 0) : headline, move);
        s.addNews(n);
        s.move(now, s.price() * (1 + move));
        announce(s, n, true);
        saveState();
        plugin.refreshMenus();
        return n;
    }

    /** Paused: prices stand still and nobody can trade. Resuming starts the clock again from now. */
    public void setPaused(boolean pause) {
        if (paused == pause) return;
        paused = pause;
        if (!pause) {
            long now = System.currentTimeMillis();
            for (Stock s : stocks.values()) s.resetClock(now);
        }
        saveState();
        plugin.refreshMenus();
    }

    // ------------------------------------------------------------------ accessors

    public boolean paused() {
        return paused;
    }

    /** The companies being traded, in stocks.yml's order. */
    public List<Stock> listed() {
        List<Stock> out = new ArrayList<>();
        for (Stock s : stocks.values()) if (s.spec().enabled()) out.add(s);
        return out;
    }

    /** A company being traded, by ticker (any case), or null. */
    public Stock listed(String id) {
        Stock s = get(id);
        return s != null && s.spec().enabled() ? s : null;
    }

    /** Any company of stocks.yml, also one not traded right now, or null. */
    public Stock get(String id) {
        return id == null ? null : stocks.get(id.trim().toUpperCase(Locale.ROOT));
    }

    public List<String> ids() {
        List<String> out = new ArrayList<>();
        for (Stock s : listed()) out.add(s.id());
        return out;
    }

    // ------------------------------------------------------------------ files

    private YamlConfiguration readState() {
        YamlConfiguration y = new YamlConfiguration();
        if (!stateFile.exists()) return y;
        try {
            y.load(stateFile);
        } catch (Exception e) {
            plugin.getLogger().log(Level.SEVERE, "data/market.yml could not be read; prices start from history or stocks.yml.", e);
        }
        return y;
    }

    private static List<Stock.News> readNews(ConfigurationSection saved) {
        List<Stock.News> out = new ArrayList<>();
        for (Map<?, ?> m : saved.getMapList("news")) {
            try {
                out.add(new Stock.News(((Number) m.get("time")).longValue(), String.valueOf(m.get("headline")),
                        ((Number) m.get("move")).doubleValue()));
            } catch (RuntimeException ignored) {
                // a damaged entry
            }
        }
        return out;
    }

    private void saveState() {
        String text = stateText();
        submit(() -> AsyncWriter.writeNow(stateFile, text, plugin.getLogger()));
    }

    private String stateText() {
        YamlConfiguration y = new YamlConfiguration();
        y.options().setHeader(List.of("bbStocks market state: prices and news. Written by the plugin every tick;",
                "edit it only with the server stopped."));
        y.set("paused", paused);
        for (Stock s : stocks.values()) {
            String p = "stocks." + s.id();
            y.set(p + ".price", s.price());
            y.set(p + ".moved", s.moved());
            List<Map<String, Object>> news = new ArrayList<>();
            for (Stock.News n : s.news()) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("time", n.time());
                m.put("headline", n.headline());
                m.put("move", n.move());
                news.add(m);
            }
            y.set(p + ".news", news);
        }
        return y.saveToString();
    }

    private void saveHistory() {
        lastHistorySave = System.currentTimeMillis();
        for (Stock s : stocks.values()) {
            String id = s.id();
            List<List<Candle>> snapshot = s.history().snapshot();
            File f = historyFile(id);
            // Formatting thousands of numbers happens on the writer thread, not the server's.
            submit(() -> AsyncWriter.writeNow(f, historyText(id, snapshot), plugin.getLogger()));
        }
    }

    private static String historyText(String id, List<List<Candle>> snapshot) {
        return PriceHistory.format(snapshot, "bbStocks price history of " + id + ", written by the plugin.");
    }

    private void submit(Runnable write) {
        try {
            writer.execute(write);
        } catch (java.util.concurrent.RejectedExecutionException stopping) {
            write.run();
        }
    }

    private File historyFile(String id) {
        return new File(historyFolder, id + ".csv");
    }

    private PriceHistory readHistory(String id) {
        File f = historyFile(id);
        if (!f.exists()) return new PriceHistory();
        try {
            return PriceHistory.parse(Files.readString(f.toPath(), StandardCharsets.UTF_8));
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Could not read " + f + "; its chart starts again.", e);
            return new PriceHistory();
        }
    }
}
