package it.bamboo.stocks.gui;

import it.bamboo.core.gui.GuiButton;
import it.bamboo.core.gui.GuiConfig;
import it.bamboo.core.gui.ItemTemplate;
import it.bamboo.core.text.Text;
import it.bamboo.core.util.Numbers;
import it.bamboo.stocks.BambooStocks;
import it.bamboo.stocks.Format;
import it.bamboo.stocks.market.PriceHistory;
import it.bamboo.stocks.market.Stock;
import it.bamboo.stocks.portfolio.Portfolio;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * What a player owns: every holding with its worth and profit, and the totals.
 * <pre>
 *  ·  ·  ·  · [totals] ·  ·  ·  ·
 *  ·  h  h  h  h  h  h  h  ·
 *  ·  h  h  h  h  h  h  h  ·        28 holdings per page
 *  ·  h  h  h  h  h  h  h  ·
 *  ·  h  h  h  h  h  h  h  ·
 *  back ·  · prev ·  next ·  ·  ·
 * </pre>
 */
public final class PortfolioMenu extends StocksMenu {

    public static final String MENU = "portfolio";
    private static final int[] SLOTS = {10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25,
            28, 29, 30, 31, 32, 33, 34, 37, 38, 39, 40, 41, 42, 43};
    private static final int SUMMARY = 4, BACK = 45, PREV = 48, NEXT = 50;

    private int page;

    public PortfolioMenu(BambooStocks plugin, Player viewer) {
        super(plugin, viewer, title(plugin, MENU + ".title", "&8Your portfolio"), 6);
    }

    @Override
    protected void build() {
        GuiConfig g = plugin.gui();
        fillEmpty(g.filler(MENU, Material.BLACK_STAINED_GLASS_PANE));
        Portfolio p = plugin.portfolios().get(viewer.getUniqueId());
        List<Map.Entry<String, Portfolio.Holding>> holdings = new ArrayList<>(p.holdings().entrySet());

        double worth = 0, cost = 0;
        for (Map.Entry<String, Portfolio.Holding> e : holdings) {
            Stock s = market().get(e.getKey());
            if (s == null) continue; // no longer on the market: no price to count
            worth += e.getValue().shares() * s.price();
            cost += e.getValue().cost();
        }
        setButton(g.template(MENU + ".summary", ItemTemplate.of(SUMMARY, Material.CHEST, "&a&lYour portfolio",
                        "&7Worth now: &f{worth}", "&7Paid: &f{cost}", "&7Profit if you sold now: {profit} &8({percent})", "",
                        "&7Profit from your sales: {realized}", "&7Fees paid: &f{fees}", "&7Trades: &f{trades}"))
                .toBuilder("worth", money(worth), "cost", money(cost), "profit", profit(worth - cost),
                        "percent", Format.percent(cost > 0 ? worth / cost - 1 : 0), "realized", profit(p.realized()),
                        "fees", money(p.fees()), "trades", Numbers.format(p.trades()))
                .build());

        int pages = Math.max(1, (holdings.size() + SLOTS.length - 1) / SLOTS.length);
        page = Math.max(0, Math.min(page, pages - 1));
        for (int i = 0; i < SLOTS.length; i++) {
            int index = page * SLOTS.length + i;
            if (index >= holdings.size()) break;
            drawHolding(holdings.get(index).getKey(), holdings.get(index).getValue(), SLOTS[i]);
        }
        if (holdings.isEmpty()) {
            setButton(g.template(MENU + ".empty", ItemTemplate.of(22, Material.MINECART, "&7You don't own any shares yet.",
                    "&eClick to open the market")).withSlot(22).toBuilder()
                    .onClick(e -> navigate(() -> new MarketMenu(plugin, viewer))).build());
        }

        setButton(g.template(MENU + ".back", ItemTemplate.of(BACK, Material.ARROW, "&c← Market", "&7Back to every company"))
                .withSlot(BACK).toBuilder().onClick(e -> navigate(() -> new MarketMenu(plugin, viewer))).build());
        if (page > 0) {
            setButton(g.template(MENU + ".previous", ItemTemplate.of(PREV, Material.ARROW, "&e← Previous page")).withSlot(PREV)
                    .toBuilder().onClick(e -> {
                        page--;
                        refresh();
                    }).build());
        }
        if (page < pages - 1) {
            setButton(g.template(MENU + ".next", ItemTemplate.of(NEXT, Material.ARROW, "&eNext page →")).withSlot(NEXT)
                    .toBuilder().onClick(e -> {
                        page++;
                        refresh();
                    }).build());
        }
    }

    private void drawHolding(String id, Portfolio.Holding h, int slot) {
        GuiConfig g = plugin.gui();
        Stock s = market().get(id);
        if (s == null) {
            put(slot, item(Material.BARRIER, Text.apply(g.string(MENU + ".delisted-name", "&7{ticker}"), "ticker", id),
                    Text.applyLines(g.lines(MENU + ".delisted-lore", List.of("&7Shares: &f{shares}",
                            "&8Not on the market any more:", "&8your shares are kept.")), "shares", Numbers.format(h.shares()))));
            return;
        }
        double value = h.shares() * s.price();
        List<String> lore = new ArrayList<>(Text.applyLines(g.lines(MENU + ".holding-lore", List.of("&7Shares: &f{shares}",
                        "&7Worth: &f{value} &8({price} each)", "&7Paid: &f{cost} &8({average} each)",
                        "&7Profit: {profit} &8({percent})", "&7Last 24 hours: {day}")),
                "shares", Numbers.format(h.shares()), "value", money(value), "price", price(s.price()), "cost", money(h.cost()),
                "average", price(h.averageCost()), "profit", profit(value - h.cost()),
                "percent", Format.percent(h.cost() > 0 ? value / h.cost() - 1 : 0),
                "day", change(s.changeSince(System.currentTimeMillis() - PriceHistory.DAY))));
        lore.add("");
        lore.addAll(miniChart(s));
        lore.add("");
        boolean traded = s.spec().enabled();
        lore.add(traded ? g.string(MENU + ".click", "&eClick to see the chart")
                : g.string(MENU + ".not-traded", "&8Not traded right now: your shares are kept."));
        String name = Text.apply(g.string(MENU + ".holding-name", "&f&l{ticker} &7{company}"), "ticker", s.id(), "company", s.name());
        ItemStack icon = item(icon(s.spec().icon()), name, lore, 1, value > h.cost());
        GuiButton.Builder b = GuiButton.builder().customItem(icon).slot(slot);
        if (traded) b.onClick(e -> navigate(() -> new StockMenu(plugin, viewer, s.id())));
        setButton(b.build());
    }
}
