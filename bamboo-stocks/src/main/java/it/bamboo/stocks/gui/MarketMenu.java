package it.bamboo.stocks.gui;

import it.bamboo.core.gui.GuiButton;
import it.bamboo.core.gui.GuiConfig;
import it.bamboo.core.gui.ItemTemplate;
import it.bamboo.core.text.Text;
import it.bamboo.core.util.Numbers;
import it.bamboo.stocks.BambooStocks;
import it.bamboo.stocks.market.PriceHistory;
import it.bamboo.stocks.market.Stock;
import it.bamboo.stocks.portfolio.Portfolio;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

/**
 * {@code /stocks}: every company, with its price, how it moved and a small chart of the last day in its tooltip.
 * <pre>
 *  ·  ·  ·  · [market] ·  ·  ·  ·
 *  ·  s  s  s  s  s  s  s  ·
 *  ·  s  s  s  s  s  s  s  ·        28 companies per page
 *  ·  s  s  s  s  s  s  s  ·
 *  ·  s  s  s  s  s  s  s  ·
 *  close ·  · prev [portfolio] next ·  · help
 * </pre>
 */
public final class MarketMenu extends StocksMenu {

    public static final String MENU = "market";
    private static final int[] SLOTS = {10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25,
            28, 29, 30, 31, 32, 33, 34, 37, 38, 39, 40, 41, 42, 43};
    private static final int HEADER = 4, CLOSE = 45, PREV = 48, PORTFOLIO = 49, NEXT = 50, HELP = 53;

    private int page;

    public MarketMenu(BambooStocks plugin, Player viewer) {
        super(plugin, viewer, title(plugin, MENU + ".title", "&8Stock market"), 6);
    }

    @Override
    protected void build() {
        GuiConfig g = plugin.gui();
        fillEmpty(g.filler(MENU, Material.BLACK_STAINED_GLASS_PANE));
        Portfolio mine = plugin.portfolios().get(viewer.getUniqueId());

        double worth = 0;
        for (var e : mine.holdings().entrySet()) {
            Stock s = market().get(e.getKey());
            if (s != null) worth += s.price() * e.getValue().shares();
        }
        setButton(g.template(MENU + ".header", ItemTemplate.of(HEADER, Material.GOLD_BLOCK, "&6&lStock market",
                        "&7Market: {status}", "&7Prices move every &f{tick}s&7.", "&7Fee on every trade: &f{fee}%", "",
                        "&7Your shares are worth &f{worth}", "&7Your balance: &f{balance}"))
                .toBuilder("status", market().paused() ? g.string(MENU + ".paused", "&cpaused") : g.string(MENU + ".open", "&aopen"),
                        "tick", plugin.settings().tickSeconds(), "fee", Numbers.format(plugin.settings().fee() * 100),
                        "worth", money(worth), "balance", money(plugin.broker().balance(viewer)))
                .build());

        List<Stock> stocks = market().listed();
        int pages = Math.max(1, (stocks.size() + SLOTS.length - 1) / SLOTS.length);
        page = Math.max(0, Math.min(page, pages - 1));
        for (int i = 0; i < SLOTS.length; i++) {
            int index = page * SLOTS.length + i;
            if (index >= stocks.size()) break;
            drawStock(stocks.get(index), SLOTS[i], mine);
        }
        if (stocks.isEmpty()) {
            put(22, item(Material.BARRIER, g.string(MENU + ".empty", "&7No companies are listed yet."), List.of()));
        }

        setButton(g.close(MENU, CLOSE).toBuilder().onClick(e -> close()).build());
        if (page > 0) {
            setButton(g.template(MENU + ".previous", ItemTemplate.of(PREV, Material.ARROW, "&e← Previous page"))
                    .toBuilder().onClick(e -> {
                        page--;
                        refresh();
                    }).build());
        }
        if (page < pages - 1) {
            setButton(g.template(MENU + ".next", ItemTemplate.of(NEXT, Material.ARROW, "&eNext page →"))
                    .toBuilder().onClick(e -> {
                        page++;
                        refresh();
                    }).build());
        }
        setButton(g.template(MENU + ".portfolio", ItemTemplate.of(PORTFOLIO, Material.CHEST, "&a&lYour portfolio",
                        "&7Shares: &f{worth}", "", "&eClick to see what you own"))
                .toBuilder("worth", money(worth)).onClick(e -> navigate(() -> new PortfolioMenu(plugin, viewer))).build());
        setButton(g.template(MENU + ".help", ItemTemplate.of(HELP, Material.BOOK, "&eHow it works",
                        "&7Buy shares of a company, sell them", "&7later: if the price went up you", "&7make money, if it went down you lose.",
                        "", "&7Prices move every &f{tick}s&7, at random:", "&7nobody knows the next move. News can",
                        "&7move a price at once.", "", "&7Every buy and sale costs a &f{fee}% &7fee."))
                .toBuilder("tick", plugin.settings().tickSeconds(), "fee", Numbers.format(plugin.settings().fee() * 100)).build());
    }

    private void drawStock(Stock s, int slot, Portfolio mine) {
        GuiConfig g = plugin.gui();
        long now = System.currentTimeMillis();
        long shares = mine.shares(s.id());
        List<String> lore = new ArrayList<>(Text.applyLines(s.spec().description()));
        if (!lore.isEmpty()) lore.add("");
        lore.addAll(Text.applyLines(g.lines(MENU + ".stock-lore", List.of("&7Price: &f{price}", "&7Last 24 hours: {day}",
                "&7Last 7 days: {week}")), "price", price(s.price()), "day", change(s.changeSince(now - PriceHistory.DAY)),
                "week", change(s.changeSince(now - 7 * PriceHistory.DAY))));
        lore.add("");
        lore.addAll(miniChart(s));
        lore.add("");
        if (shares > 0) {
            Portfolio.Holding h = mine.holding(s.id());
            double value = shares * s.price();
            lore.add(Text.apply(g.string(MENU + ".owned", "&7You own &f{shares}&7: &f{value} {profit}"),
                    "shares", Numbers.format(shares), "value", money(value), "profit", profit(value - h.cost())));
        }
        lore.add(g.string(MENU + ".click", "&eClick to see the chart"));
        String name = Text.apply(g.string(MENU + ".stock-name", "&f&l{ticker} &7{company}"), "ticker", s.id(), "company", s.name());
        setButton(GuiButton.builder().customItem(item(icon(s.spec().icon()), name, lore, 1, shares > 0))
                .slot(slot).onClick(e -> navigate(() -> new StockMenu(plugin, viewer, s.id()))).build());
    }
}
