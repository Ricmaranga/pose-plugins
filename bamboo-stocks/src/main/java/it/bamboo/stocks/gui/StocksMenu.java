package it.bamboo.stocks.gui;

import it.bamboo.core.gui.BambooGui;
import it.bamboo.core.gui.GuiConfig;
import it.bamboo.core.item.ItemBuilder;
import it.bamboo.core.item.Skulls;
import it.bamboo.core.text.Text;
import it.bamboo.stocks.BambooStocks;
import it.bamboo.stocks.Format;
import it.bamboo.stocks.chart.MiniChart;
import it.bamboo.stocks.market.Candle;
import it.bamboo.stocks.market.Market;
import it.bamboo.stocks.market.PriceHistory;
import it.bamboo.stocks.market.Stock;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** Base of the market's menus: they redraw after every price move, and share how prices and changes look. */
public abstract class StocksMenu extends BambooGui<BambooStocks> {

    protected StocksMenu(BambooStocks plugin, Player viewer, String title, int rows) {
        super(plugin, viewer, title, rows);
    }

    /** Called after every market tick while the menu is open. */
    public void onTick() {
        refresh();
    }

    protected Market market() {
        return plugin.market();
    }

    /** Puts an item without a click action. */
    protected void put(int slot, ItemStack item) {
        if (slot < 0 || slot >= inventory.getSize()) return;
        buttons.remove(slot);
        inventory.setItem(slot, item);
    }

    protected static String title(BambooStocks plugin, String path, String def, Object... placeholders) {
        return Text.apply(plugin.gui().string(path, def), placeholders);
    }

    // ------------------------------------------------------------------ how things look

    protected String money(double amount) {
        return plugin.broker().money(amount);
    }

    /** A share price, with gui.yml's {@code price-format}. */
    protected String price(double price) {
        return Text.apply(plugin.gui().string("price-format", "{price}"), "price", Format.number(price));
    }

    /** {@code "&a▲ +2.31%"}, {@code "&c▼ -1.20%"} or {@code "&7= 0.00%"} (gui.yml {@code change.*}). */
    protected String change(double share) {
        String pct = Format.percent(share);
        String key = pct.startsWith("+") ? "up" : pct.startsWith("-") ? "down" : "flat";
        String def = switch (key) {
            case "up" -> "&a▲ {change}";
            case "down" -> "&c▼ {change}";
            default -> "&7= {change}";
        };
        return Text.apply(plugin.gui().string("change." + key, def), "change", pct);
    }

    /** {@code "&a+$12.50"} or {@code "&c-$3.20"}. */
    protected String profit(double amount) {
        return (amount >= 0 ? "&a+" : "&c-") + money(Math.abs(amount));
    }

    /** A stock's icon from stocks.yml: a material or {@code head-<base64>}. */
    protected static ItemStack icon(String spec) {
        if (spec != null && spec.regionMatches(true, 0, "head-", 0, 5)) return Skulls.fromBase64(spec.substring(5));
        Material m = spec == null ? null : Material.matchMaterial(spec.trim());
        return new ItemStack(m != null && m.isItem() && !m.isAir() ? m : Material.PAPER);
    }

    protected static ItemStack item(ItemStack base, String name, List<String> lore, int amount, boolean glow) {
        ItemBuilder b = ItemBuilder.of(base).name(name).hideExtras().amount(Math.max(1, amount)).glow(glow);
        if (lore != null && !lore.isEmpty()) b.lore(lore);
        return b.build();
    }

    protected static ItemStack item(Material m, String name, List<String> lore) {
        return item(new ItemStack(m), name, lore, 1, false);
    }

    protected Material material(String path, Material def) {
        return plugin.gui().material(path, def);
    }

    /** The last 24 hours of {@code s} as a small text chart, one column an hour (gui.yml {@code mini-chart}). */
    protected List<String> miniChart(Stock s) {
        GuiConfig g = plugin.gui();
        int columns = Math.max(4, Math.min(40, g.number("mini-chart.columns", 24)));
        int lines = Math.max(1, Math.min(8, g.number("mini-chart.lines", 4)));
        PriceHistory.View v = s.history().view(System.currentTimeMillis(), PriceHistory.DAY / columns / PriceHistory.MINUTE * PriceHistory.MINUTE, columns, 0);
        List<Double> values = new ArrayList<>(columns);
        double prev = v.before(), first = v.before(), last = Double.NaN;
        for (Candle c : v.columns()) {
            if (c != null) {
                if (Double.isNaN(first)) first = c.open();
                prev = c.close();
            }
            values.add(prev);
            if (!Double.isNaN(prev)) last = prev;
        }
        MiniChart.Style d = MiniChart.Style.DEFAULT;
        MiniChart.Style style = new MiniChart.Style(g.string("mini-chart.full", d.full()), g.string("mini-chart.half", d.half()),
                g.string("mini-chart.up", d.up()), g.string("mini-chart.up-fill", d.upFill()), g.string("mini-chart.down", d.down()),
                g.string("mini-chart.down-fill", d.downFill()), g.string("mini-chart.empty", d.empty()));
        return MiniChart.render(values, lines, Double.isNaN(first) || Double.isNaN(last) || last >= first, style);
    }

    /** "5m", "3h", "2d": how long ago. */
    protected static String ago(long ms) {
        long s = Math.max(0, ms / 1000);
        if (s < 60) return s + "s";
        if (s < 3600) return s / 60 + "m";
        if (s < 86400) return s / 3600 + "h";
        return s / 86400 + "d";
    }
}
