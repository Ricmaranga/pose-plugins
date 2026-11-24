package it.bamboo.stocks.portfolio;

import it.bamboo.core.BambooCore;
import it.bamboo.core.economy.Cost;
import it.bamboo.core.economy.Currency;
import it.bamboo.core.economy.Price;
import it.bamboo.core.economy.Transactions;
import it.bamboo.core.util.Numbers;
import it.bamboo.stocks.BambooStocks;
import it.bamboo.stocks.Format;
import it.bamboo.stocks.market.Stock;
import org.bukkit.entity.Player;

import java.util.logging.Level;

/**
 * Buys and sells shares at the current price. A buy takes the money first and then adds the shares; a sale removes
 * the shares first and then pays, and gives them back if the payment fails, so a trade never creates shares or
 * money. Every change to a portfolio is saved at once. Tells the player what happened. Main thread only.
 */
public final class Broker {

    private final BambooStocks plugin;

    public Broker(BambooStocks plugin) {
        this.plugin = plugin;
    }

    public Currency currency() {
        return BambooCore.get().currencies().get(plugin.settings().currency());
    }

    /** An amount in the market's currency, e.g. {@code "$1,250.50"}. */
    public String money(double amount) {
        Currency c = currency();
        return c == null ? Numbers.format(amount) : c.format(amount);
    }

    public double balance(Player player) {
        Currency c = currency();
        return c == null || !c.isAvailable() ? 0 : c.balance(player);
    }

    private boolean whole() {
        Currency c = currency();
        return c != null && c.isWholeNumber();
    }

    public TradeMath.Quote quoteBuy(Stock s, long shares) {
        return TradeMath.buy(s.price(), shares, plugin.settings().fee(), whole());
    }

    public TradeMath.Quote quoteSell(Stock s, long shares) {
        return TradeMath.sell(s.price(), shares, plugin.settings().fee(), whole());
    }

    /** Most shares of {@code s} the player can buy now: their money and the holding limit. */
    public long maxBuy(Player player, Stock s) {
        long room = plugin.settings().maxShares() - plugin.portfolios().get(player.getUniqueId()).shares(s.id());
        return TradeMath.affordable(s.price(), plugin.settings().fee(), whole(), balance(player), room);
    }

    public boolean buy(Player player, Stock s, long shares) {
        if (!canTrade(player, s)) return false;
        if (shares <= 0) {
            fail(player, "trade.nothing");
            return false;
        }
        Portfolio p = plugin.portfolios().get(player.getUniqueId());
        long held = p.shares(s.id()), max = plugin.settings().maxShares();
        if (held + shares > max) {
            fail(player, "trade.max-shares", "max", max, "ticker", s.id(), "shares", held);
            return false;
        }
        TradeMath.Quote q = quoteBuy(s, shares);
        Currency c = currency();
        Transactions.Result r = Transactions.charge(player, Price.of(new Cost(c.id(), q.total())), BambooCore.get().currencies());
        if (!r.ok()) {
            Transactions.notify(player, r, BambooCore.get().currencies());
            plugin.settings().sound("error").play(player);
            return false;
        }
        p.bought(s.id(), shares, q.total(), q.fee());
        plugin.portfolios().save(player.getUniqueId());
        plugin.messages().send(player, "trade.bought", "shares", shares, "ticker", s.id(), "company", s.name(),
                "price", Format.number(q.price()), "total", money(q.total()), "fee", money(q.fee()));
        plugin.settings().sound("buy").play(player);
        return true;
    }

    public boolean sell(Player player, Stock s, long shares) {
        if (!canTrade(player, s)) return false;
        Portfolio p = plugin.portfolios().get(player.getUniqueId());
        long held = p.shares(s.id());
        if (held <= 0) {
            fail(player, "trade.no-shares", "ticker", s.id());
            return false;
        }
        if (shares <= 0) {
            fail(player, "trade.nothing");
            return false;
        }
        if (shares > held) {
            fail(player, "trade.not-enough-shares", "ticker", s.id(), "shares", held);
            return false;
        }
        TradeMath.Quote q = quoteSell(s, shares);
        double basis = p.sold(s.id(), shares, q.total(), q.fee());
        plugin.portfolios().save(player.getUniqueId());
        boolean paid;
        try {
            paid = q.total() <= 0 || currency().deposit(player, q.total());
        } catch (RuntimeException e) {
            plugin.getLogger().log(Level.SEVERE, "Currency '" + plugin.settings().currency() + "' threw while paying " + player.getName(), e);
            paid = false;
        }
        if (!paid) {
            p.undoSale(s.id(), shares, basis, q.total(), q.fee());
            plugin.portfolios().save(player.getUniqueId());
            fail(player, "trade.payout-failed");
            return false;
        }
        double profit = q.total() - basis;
        plugin.messages().send(player, "trade.sold", "shares", shares, "ticker", s.id(), "company", s.name(),
                "price", Format.number(q.price()), "total", money(q.total()), "fee", money(q.fee()),
                "profit", (profit >= 0 ? "&a+" : "&c-") + money(Math.abs(profit)));
        plugin.settings().sound("sell").play(player);
        return true;
    }

    private boolean canTrade(Player player, Stock s) {
        if (!player.hasPermission(BambooStocks.TRADE_PERMISSION)) {
            fail(player, "command.no-permission");
            return false;
        }
        if (s == null || !s.spec().enabled()) {
            fail(player, "market.not-traded", "ticker", s == null ? "?" : s.id());
            return false;
        }
        if (plugin.market().paused()) {
            fail(player, "market.paused");
            return false;
        }
        Currency c = currency();
        if (c == null || !c.isAvailable()) {
            fail(player, "market.currency-unavailable", "currency", plugin.settings().currency());
            return false;
        }
        return true;
    }

    private void fail(Player player, String key, Object... placeholders) {
        plugin.messages().send(player, key, placeholders);
        plugin.settings().sound("error").play(player);
    }
}
