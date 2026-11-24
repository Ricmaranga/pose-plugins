package it.bamboo.stocks.gui;

import it.bamboo.core.gui.GuiButton;
import it.bamboo.core.gui.GuiConfig;
import it.bamboo.core.gui.ItemTemplate;
import it.bamboo.core.text.Text;
import it.bamboo.core.util.Numbers;
import it.bamboo.stocks.BambooStocks;
import it.bamboo.stocks.Format;
import it.bamboo.stocks.chart.BlockChart;
import it.bamboo.stocks.config.StocksSettings;
import it.bamboo.stocks.market.Candle;
import it.bamboo.stocks.market.PriceHistory;
import it.bamboo.stocks.market.Stock;
import it.bamboo.stocks.portfolio.Portfolio;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * One company: a 9 × 5 chart of its price and the buttons to trade it.
 * <pre>
 *  c  c  c  c  c  c  c  c  c      each column is a period (oldest left, now right), filled up to its closing price:
 *  c  c  c  c  c  c  c  c  c      the top cell is the line, the cells below the area; green when the chart is up,
 *  c  c  c  c  c  c  c  c  c      red when it is down, grey over periods without trading. Hovering a column shows
 *  c  c  c  c  c  c  c  c  c      its prices.
 *  c  c  c  c  c  c  c  c  c
 *  back ◀ [length] ▶ [info] news BUY SELL portfolio
 * </pre>
 */
public final class StockMenu extends StocksMenu {

    public static final String MENU = "stock";
    public static final String CHART = "chart";
    private static final int COLUMNS = 9, ROWS = 5;
    private static final int BACK = 45, OLDER = 46, LENGTH = 47, NEWER = 48, INFO = 49, NEWS = 50, BUY = 51, SELL = 52, PORTFOLIO = 53;

    private final String stockId;
    private int timeframe;
    /** Columns scrolled into the past (0 = the chart ends now). */
    private int back;

    public StockMenu(BambooStocks plugin, Player viewer, String stockId) {
        super(plugin, viewer, menuTitle(plugin, stockId), 6);
        this.stockId = stockId;
        this.timeframe = plugin.settings().defaultTimeframe();
    }

    private static String menuTitle(BambooStocks plugin, String id) {
        Stock s = plugin.market().get(id);
        return title(plugin, MENU + ".title", "&8{ticker} &7· &8{company}", "ticker", id, "company", s == null ? id : s.name());
    }

    @Override
    protected void build() {
        Stock s = market().listed(stockId);
        if (s == null) {
            abort(plugin.messages().get("market.not-traded", "ticker", stockId));
            return;
        }
        GuiConfig g = plugin.gui();
        fillEmpty(g.filler(MENU, Material.BLACK_STAINED_GLASS_PANE));
        List<StocksSettings.Timeframe> frames = plugin.settings().timeframes();
        timeframe = Math.max(0, Math.min(timeframe, frames.size() - 1));
        StocksSettings.Timeframe tf = frames.get(timeframe);

        long now = System.currentTimeMillis();
        PriceHistory.View view = s.history().view(now, tf.column(), COLUMNS, back);
        BlockChart.Layout chart = BlockChart.layout(view.columns(), view.before(), ROWS);
        drawChart(chart, view, tf);

        setButton(g.template(MENU + ".back", ItemTemplate.of(BACK, Material.ARROW, "&c← Market", "&7Back to every company"))
                .withSlot(BACK).toBuilder().onClick(e -> navigate(() -> new MarketMenu(plugin, viewer))).build());
        drawScroll(view);
        drawLength(frames);
        drawInfo(s, chart, tf);
        drawNews(s, now);
        drawTrade(s);
        setButton(g.template(MENU + ".portfolio", ItemTemplate.of(PORTFOLIO, Material.CHEST, "&a&lYour portfolio",
                        "&eClick to see what you own")).withSlot(PORTFOLIO).toBuilder()
                .onClick(e -> navigate(() -> new PortfolioMenu(plugin, viewer))).build());
    }

    // ------------------------------------------------------------------ the chart

    private void drawChart(BlockChart.Layout chart, PriceHistory.View view, StocksSettings.Timeframe tf) {
        GuiConfig g = plugin.gui();
        ItemStack sky = itemOrPane(material(CHART + ".background", Material.BLACK_STAINED_GLASS_PANE));
        if (chart.isEmpty()) {
            for (int i = 0; i < COLUMNS * ROWS; i++) put(i, sky);
            put(22, item(Material.CLOCK, g.string(CHART + ".no-prices", "&7No prices in this period yet."), List.of()));
            return;
        }
        boolean up = chart.up();
        Material line = material(CHART + (up ? ".up-line" : ".down-line"), up ? Material.LIME_CONCRETE : Material.RED_CONCRETE);
        Material area = material(CHART + (up ? ".up-area" : ".down-area"), up ? Material.LIME_STAINED_GLASS_PANE : Material.RED_STAINED_GLASS_PANE);
        Material closedLine = material(CHART + ".closed-line", Material.GRAY_CONCRETE);
        Material closedArea = material(CHART + ".closed-area", Material.GRAY_STAINED_GLASS_PANE);
        Material skyMat = material(CHART + ".background", Material.BLACK_STAINED_GLASS_PANE);
        for (int col = 0; col < COLUMNS; col++) {
            BlockChart.Column c = chart.columns().get(col);
            boolean newest = col == COLUMNS - 1 && back == 0;
            if (c.level() == 0) {
                for (int row = 0; row < ROWS; row++) put(row * COLUMNS + col, sky);
                continue;
            }
            long start = view.firstStart() + col * view.column();
            String name = "&f" + periodLabel(start, view.column(), newest);
            List<String> lore = columnLore(c);
            for (int row = 0; row < ROWS; row++) {
                BlockChart.Cell cell = chart.cell(col, row);
                Material m = switch (cell) {
                    case LINE -> c.carried() ? closedLine : line;
                    case AREA -> c.carried() ? closedArea : area;
                    case SKY -> skyMat;
                };
                List<String> l = new ArrayList<>(lore);
                l.add(Text.apply(g.string(CHART + ".row", "&8This row: ≈ {price}"), "price", price(chart.rowPrice(row))));
                put(row * COLUMNS + col, item(new ItemStack(m), name, l, 1, newest && cell == BlockChart.Cell.LINE));
            }
        }
    }

    private List<String> columnLore(BlockChart.Column c) {
        GuiConfig g = plugin.gui();
        List<String> lore = new ArrayList<>();
        Candle k = c.candle();
        if (k == null) {
            lore.addAll(Text.applyLines(g.lines(CHART + ".closed-lore", List.of("&7Price: &f{price}", "&8No trading in this period.")),
                    "price", price(c.close())));
            return lore;
        }
        lore.addAll(Text.applyLines(g.lines(CHART + ".column-lore", List.of("&7Close: &f{close} {change}",
                        "&7High: &f{high} &8· &7Low: &f{low}", "&7Open: &f{open}")),
                "close", price(k.close()), "change", change(c.change()), "high", price(k.high()), "low", price(k.low()),
                "open", price(k.open())));
        return lore;
    }

    /** "14:03 – 14:10", "23 Nov 22:40 – 01:20", "3 Nov – 9 Nov"; the newest ends with "now". */
    private String periodLabel(long start, long column, boolean newest) {
        GuiConfig g = plugin.gui();
        ZoneId zone = plugin.settings().zone();
        DateTimeFormatter time = formatter(g.string(CHART + ".time-format", "HH:mm"), "HH:mm");
        DateTimeFormatter date = formatter(g.string(CHART + ".date-format", "d MMM"), "d MMM");
        String now = g.string(CHART + ".now", "now");
        ZonedDateTime from = Instant.ofEpochMilli(start).atZone(zone);
        ZonedDateTime to = Instant.ofEpochMilli(start + column).atZone(zone);
        if (column < PriceHistory.DAY) {
            boolean today = from.toLocalDate().equals(LocalDate.now(zone));
            return (today ? "" : date.format(from) + " ") + time.format(from) + " – " + (newest ? now : time.format(to));
        }
        String first = date.format(from);
        if (newest) return first + " – " + now;
        return column == PriceHistory.DAY ? first : first + " – " + date.format(to.minusNanos(1));
    }

    private static DateTimeFormatter formatter(String pattern, String def) {
        try {
            return DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH);
        } catch (IllegalArgumentException e) {
            return DateTimeFormatter.ofPattern(def, Locale.ENGLISH);
        }
    }

    private static ItemStack itemOrPane(Material m) {
        return item(new ItemStack(m), " ", List.of(), 1, false);
    }

    // ------------------------------------------------------------------ controls

    private void drawScroll(PriceHistory.View view) {
        GuiConfig g = plugin.gui();
        // Older prices exist when something was recorded before the chart's first column.
        if (!Double.isNaN(view.before())) {
            setButton(g.template(MENU + ".older", ItemTemplate.of(OLDER, Material.ARROW, "&e◀ Older",
                            "&7Click: a bit back in time", "&7Shift-click: a whole chart back")).withSlot(OLDER).toBuilder()
                    .onLeft(e -> scroll(3)).onRight(e -> scroll(3)).onShiftLeft(e -> scroll(COLUMNS)).onShiftRight(e -> scroll(COLUMNS)).build());
        }
        if (back > 0) {
            setButton(g.template(MENU + ".newer", ItemTemplate.of(NEWER, Material.ARROW, "&eNewer ▶",
                            "&7Click: a bit forward", "&7Shift-click: back to now")).withSlot(NEWER).toBuilder()
                    .onLeft(e -> scroll(-3)).onRight(e -> scroll(-3)).onShiftLeft(e -> scroll(-back)).onShiftRight(e -> scroll(-back)).build());
        } else {
            setButton(g.template(MENU + ".live", ItemTemplate.of(NEWER, Material.LIME_DYE, "&a● Live",
                    "&7The chart ends now and moves", "&7with every price change.")).withSlot(NEWER).toBuilder().build());
        }
    }

    private void scroll(int columns) {
        back = Math.max(0, back + columns);
        plugin.settings().sound("click").play(viewer);
        refresh();
    }

    private void drawLength(List<StocksSettings.Timeframe> frames) {
        GuiConfig g = plugin.gui();
        List<String> lore = new ArrayList<>();
        for (int i = 0; i < frames.size(); i++) {
            String key = i == timeframe ? ".length-current" : ".length-other";
            lore.add(Text.apply(g.string(MENU + key, i == timeframe ? "&a▶ {name}" : "&7  {name}"), "name", frames.get(i).name()));
        }
        lore.add("");
        lore.addAll(g.lines(MENU + ".length-hint", List.of("&eLeft-click: longer", "&eRight-click: shorter")));
        String name = Text.apply(g.string(MENU + ".length-name", "&eChart: &f{name}"), "name", frames.get(timeframe).name());
        setButton(GuiButton.builder().customItem(item(new ItemStack(material(MENU + ".length-material", Material.CLOCK)), name, lore, 1, false))
                .slot(LENGTH).onLeft(e -> length(1)).onShiftLeft(e -> length(1)).onRight(e -> length(-1)).onShiftRight(e -> length(-1)).build());
    }

    private void length(int step) {
        int n = plugin.settings().timeframes().size();
        timeframe = Math.floorMod(timeframe + step, n);
        back = 0;
        plugin.settings().sound("click").play(viewer);
        refresh();
    }

    private void drawInfo(Stock s, BlockChart.Layout chart, StocksSettings.Timeframe tf) {
        GuiConfig g = plugin.gui();
        long now = System.currentTimeMillis();
        List<String> lore = new ArrayList<>(Text.applyLines(s.spec().description()));
        if (!lore.isEmpty()) lore.add("");
        double high = Double.NEGATIVE_INFINITY, low = Double.POSITIVE_INFINITY;
        for (BlockChart.Column c : chart.columns()) {
            if (c.candle() == null) continue;
            high = Math.max(high, c.candle().high());
            low = Math.min(low, c.candle().low());
        }
        lore.addAll(Text.applyLines(g.lines(MENU + ".info-lore", List.of("&7Price: &f{price}", "&7Last 24 hours: {day}",
                        "&7This chart ({length}): {chart}", "&7High: &f{high} &8· &7Low: &f{low}")),
                "price", price(s.price()), "day", change(s.changeSince(now - PriceHistory.DAY)), "length", tf.name(),
                "chart", change(chart.change()), "high", high > 0 ? price(high) : "-", "low", low < Double.POSITIVE_INFINITY ? price(low) : "-"));
        lore.add("");
        Portfolio.Holding h = plugin.portfolios().get(viewer.getUniqueId()).holding(s.id());
        if (h == null) {
            lore.add(g.string(MENU + ".none-owned", "&7You don't own any yet."));
        } else {
            double value = h.shares() * s.price();
            lore.addAll(Text.applyLines(g.lines(MENU + ".owned-lore", List.of("&7You own: &f{shares} &7shares",
                            "&7Worth: &f{value}", "&7Paid: &f{cost} &8({average} each)", "&7Profit: {profit} &8({percent})")),
                    "shares", Numbers.format(h.shares()), "value", money(value), "cost", money(h.cost()),
                    "average", price(h.averageCost()), "profit", profit(value - h.cost()),
                    "percent", Format.percent(h.cost() > 0 ? value / h.cost() - 1 : 0)));
        }
        lore.add("");
        lore.add(Text.apply(g.string(MENU + ".moves", "&8Prices move every {tick}s."), "tick", plugin.settings().tickSeconds()));
        String name = Text.apply(g.string(MENU + ".info-name", "&f&l{ticker} &7{company} &8· &f{price}"),
                "ticker", s.id(), "company", s.name(), "price", price(s.price()));
        put(INFO, item(icon(s.spec().icon()), name, lore, 1, false));
    }

    private void drawNews(Stock s, long now) {
        GuiConfig g = plugin.gui();
        List<String> lore = new ArrayList<>();
        for (Stock.News n : s.news()) {
            lore.add(Text.apply(g.string(MENU + ".news-line", "&8{ago} ago &7{headline} {change}"),
                    "ago", ago(now - n.time()), "headline", n.headline(), "change", change(n.move())));
        }
        if (lore.isEmpty()) lore.add(g.string(MENU + ".no-news", "&7Nothing new lately."));
        put(NEWS, item(new ItemStack(material(MENU + ".news-material", Material.PAPER)),
                g.string(MENU + ".news-name", "&e&lNews"), lore, 1, false));
    }

    private void drawTrade(Stock s) {
        GuiConfig g = plugin.gui();
        if (market().paused()) {
            ItemStack closed = item(Material.GRAY_CONCRETE, g.string(MENU + ".closed", "&7Trading is paused"), List.of());
            put(BUY, closed);
            put(SELL, closed);
            return;
        }
        Object[] ph = {"price", price(s.price()), "fee", Numbers.format(plugin.settings().fee() * 100),
                "max", Numbers.format(plugin.broker().maxBuy(viewer, s)), "ticker", s.id()};
        setButton(g.template(MENU + ".buy", ItemTemplate.of(BUY, Material.LIME_CONCRETE, "&a&lBUY",
                        "&7Price: &f{price} &7a share", "&7Fee: &f{fee}%", "&7You can buy up to &f{max}&7.", "",
                        "&eClick to choose how many")).withSlot(BUY).toBuilder(ph)
                .onClick(e -> navigate(() -> new TradeMenu(plugin, viewer, this, s.id(), TradeMenu.Side.BUY))).build());
        long held = plugin.portfolios().get(viewer.getUniqueId()).shares(s.id());
        if (held <= 0) {
            setButton(g.template(MENU + ".sell-none", ItemTemplate.of(SELL, Material.GRAY_CONCRETE, "&7SELL",
                    "&8You don't own any {ticker}.")).withSlot(SELL).toBuilder(ph).build());
        } else {
            setButton(g.template(MENU + ".sell", ItemTemplate.of(SELL, Material.RED_CONCRETE, "&c&lSELL",
                            "&7You own &f{shares}&7, worth &f{value}&7.", "", "&eClick to choose how many"))
                    .withSlot(SELL).toBuilder("shares", Numbers.format(held), "value", money(held * s.price()))
                    .onClick(e -> navigate(() -> new TradeMenu(plugin, viewer, this, s.id(), TradeMenu.Side.SELL))).build());
        }
    }

    public String stockId() {
        return stockId;
    }
}
