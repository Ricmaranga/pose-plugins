package it.bamboo.stocks.gui;

import it.bamboo.core.gui.GuiButton;
import it.bamboo.core.gui.GuiConfig;
import it.bamboo.core.gui.ItemTemplate;
import it.bamboo.core.text.Text;
import it.bamboo.core.util.Numbers;
import it.bamboo.stocks.BambooStocks;
import it.bamboo.stocks.market.Stock;
import it.bamboo.stocks.portfolio.Portfolio;
import it.bamboo.stocks.portfolio.TradeMath;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Choosing how many shares to buy or sell. The quote follows the price while the menu is open; the trade happens at
 * the price of the moment the player confirms.
 * <pre>
 *  ·  ·  ·  · [stock] ·  ·  ·  ·
 *  · -100 -10 -1 [shares] +1 +10 +100 ·
 *  ·  ·  · one ·  max ·  ·  ·
 *  back ·  ·  · CONFIRM ·  ·  ·  ·
 * </pre>
 */
public final class TradeMenu extends StocksMenu {

    public enum Side {BUY, SELL}

    public static final String MENU = "trade";
    private static final int INFO = 4, AMOUNT = 13, ONE = 21, MAX = 23, BACK = 27, CONFIRM = 31;
    private static final int[] STEP_SLOTS = {10, 11, 12, 14, 15, 16};
    private static final long[] STEPS = {-100, -10, -1, 1, 10, 100};

    private final StockMenu parent;
    private final String stockId;
    private final Side side;
    private long shares = 1;

    public TradeMenu(BambooStocks plugin, Player viewer, StockMenu parent, String stockId, Side side) {
        super(plugin, viewer, title(plugin, MENU + (side == Side.BUY ? ".title-buy" : ".title-sell"),
                side == Side.BUY ? "&8Buy {ticker}" : "&8Sell {ticker}", "ticker", stockId), 4);
        this.parent = parent;
        this.stockId = stockId;
        this.side = side;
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
        Portfolio.Holding h = plugin.portfolios().get(viewer.getUniqueId()).holding(s.id());
        long held = h == null ? 0 : h.shares();
        long max = max(s, held);
        shares = Math.max(1, Math.min(shares, Math.max(1, max)));

        List<String> info = new ArrayList<>(Text.applyLines(g.lines(MENU + ".info-lore", List.of("&7Price: &f{price} &7a share",
                        "&7You own: &f{held}", "&7Your balance: &f{balance}")),
                "price", price(s.price()), "held", Numbers.format(held), "balance", money(plugin.broker().balance(viewer))));
        put(INFO, item(icon(s.spec().icon()), Text.apply(g.string(MENU + ".info-name", "&f&l{ticker} &7{company}"),
                "ticker", s.id(), "company", s.name()), info, 1, false));

        for (int i = 0; i < STEPS.length; i++) {
            long step = STEPS[i];
            boolean plus = step > 0;
            String name = Text.apply(g.string(MENU + (plus ? ".plus" : ".minus"), plus ? "&a+{n}" : "&c-{n}"), "n", Math.abs(step));
            Material m = material(MENU + (plus ? ".plus-material" : ".minus-material"),
                    plus ? Material.LIME_STAINED_GLASS_PANE : Material.RED_STAINED_GLASS_PANE);
            setButton(GuiButton.builder().customItem(item(new ItemStack(m), name,
                            g.lines(MENU + ".step-lore", List.of("&7Shift-click: ten times as many")), (int) Math.min(64, Math.abs(step)), false))
                    .slot(STEP_SLOTS[i]).onLeft(e -> change(step, max)).onRight(e -> change(step, max))
                    .onShiftLeft(e -> change(step * 10, max)).onShiftRight(e -> change(step * 10, max)).build());
        }

        setButton(g.template(MENU + ".amount", ItemTemplate.of(AMOUNT, Material.GOLD_INGOT, "&6&l{shares} &6shares",
                        "&7Up to &f{max} &7now.", "", "&eClick: type a number"))
                .withSlot(AMOUNT).toBuilder("shares", Numbers.format(shares), "max", Numbers.format(max))
                .amount((int) Math.min(64, shares)).onClick(e -> promptAmount(s)).build());
        setButton(g.template(MENU + ".one", ItemTemplate.of(ONE, Material.IRON_NUGGET, "&71 share")).withSlot(ONE)
                .toBuilder().onClick(e -> set(1, max)).build());
        String maxPath = side == Side.BUY ? ".max" : ".all";
        setButton(g.template(MENU + maxPath, side == Side.BUY
                        ? ItemTemplate.of(MAX, Material.GOLD_NUGGET, "&6As many as I can: &f{max}")
                        : ItemTemplate.of(MAX, Material.GOLD_NUGGET, "&6All of them: &f{max}"))
                .withSlot(MAX).toBuilder("max", Numbers.format(max)).onClick(e -> set(max, max)).build());

        setButton(g.template(MENU + ".back", ItemTemplate.of(BACK, Material.ARROW, "&c← Chart")).withSlot(BACK)
                .toBuilder().onClick(e -> navigate(() -> parent)).build());
        drawConfirm(s, held, max);
    }

    private long max(Stock s, long held) {
        return side == Side.BUY ? plugin.broker().maxBuy(viewer, s) : held;
    }

    private void drawConfirm(Stock s, long held, long max) {
        GuiConfig g = plugin.gui();
        boolean buy = side == Side.BUY;
        TradeMath.Quote q = buy ? plugin.broker().quoteBuy(s, shares) : plugin.broker().quoteSell(s, shares);
        Object[] ph = {"shares", Numbers.format(shares), "ticker", s.id(), "price", price(s.price()),
                "value", money(q.value()), "fee", money(q.fee()), "fee_percent", Numbers.format(plugin.settings().fee() * 100),
                "total", money(q.total()), "balance", money(plugin.broker().balance(viewer)), "held", Numbers.format(held)};
        List<String> lore;
        if (buy) {
            lore = new ArrayList<>(Text.applyLines(g.lines(MENU + ".buy-lore", List.of("&7Price: &f{price} &7a share",
                    "&7Value: &f{value}", "&7Fee ({fee_percent}%): &f{fee}", "&7You pay: &e{total}", "", "&7Your balance: &f{balance}")), ph));
            if (shares > max) lore.add(g.string(MENU + ".too-many", "&cThat's more than you can buy now."));
        } else {
            Portfolio.Holding h = plugin.portfolios().get(viewer.getUniqueId()).holding(s.id());
            double basis = h == null || h.shares() <= 0 ? 0 : h.cost() * Math.min(shares, h.shares()) / h.shares();
            lore = new ArrayList<>(Text.applyLines(g.lines(MENU + ".sell-lore", List.of("&7Price: &f{price} &7a share",
                    "&7Value: &f{value}", "&7Fee ({fee_percent}%): &f{fee}", "&7You get: &e{total}", "",
                    "&7Profit on these shares: {profit}")), with(ph, "profit", profit(q.total() - basis))));
            if (shares > held) lore.add(g.string(MENU + ".too-many-sell", "&cYou only own {held}.").replace("{held}", Numbers.format(held)));
        }
        lore.add("");
        lore.add(g.string(MENU + ".price-moves", "&8The price may move before you click."));
        String name = Text.apply(g.string(MENU + (buy ? ".confirm-buy" : ".confirm-sell"),
                buy ? "&a&lBUY {shares} {ticker}" : "&c&lSELL {shares} {ticker}"), ph);
        Material m = material(MENU + (buy ? ".confirm-buy-material" : ".confirm-sell-material"), buy ? Material.LIME_CONCRETE : Material.RED_CONCRETE);
        setButton(GuiButton.builder().customItem(item(new ItemStack(m), name, lore, 1, true))
                .slot(CONFIRM).onClick(e -> confirm(s)).build());
    }

    private void confirm(Stock s) {
        boolean done = side == Side.BUY ? plugin.broker().buy(viewer, s, shares) : plugin.broker().sell(viewer, s, shares);
        if (done) navigate(() -> parent);
        else refresh();
    }

    private void change(long step, long max) {
        set(shares + step, max);
    }

    private void set(long amount, long max) {
        long cap = Math.max(1, max);
        shares = Math.max(1, Math.min(cap, amount));
        plugin.settings().sound("click").play(viewer);
        refresh();
    }

    private void promptAmount(Stock s) {
        ask("trade.enter-amount", text -> {
            String t = text.trim().toLowerCase(Locale.ROOT);
            if (t.equals("max") || t.equals("all")) {
                shares = Long.MAX_VALUE; // clamped to the maximum when the menu is drawn
            } else {
                Double v = Numbers.parseDouble(t);
                if (v == null || v < 1 || v > 1e15) plugin.messages().send(viewer, "trade.invalid-amount", "input", text);
                else shares = (long) Math.floor(v);
            }
            open();
        }, this::open, "ticker", s.id(), "price", price(s.price()));
    }

    /** Placeholder arrays: the extra pairs first, because the first pair for a key wins. */
    private static Object[] with(Object[] base, Object... more) {
        Object[] out = new Object[base.length + more.length];
        System.arraycopy(more, 0, out, 0, more.length);
        System.arraycopy(base, 0, out, more.length, base.length);
        return out;
    }
}
