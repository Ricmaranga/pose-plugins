package it.bamboo.casino.money;

import it.bamboo.casino.BambooCasino;
import it.bamboo.casino.Game;
import it.bamboo.casino.config.CasinoSettings;
import it.bamboo.casino.config.GameSettings;
import it.bamboo.core.BambooCore;
import it.bamboo.core.economy.Cost;
import it.bamboo.core.economy.Currency;
import it.bamboo.core.economy.Price;
import it.bamboo.core.economy.Transactions;
import it.bamboo.core.util.Numbers;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.UUID;
import java.util.logging.Level;

/**
 * Every bet and payout goes through here: limits, withdrawal, the ledger, stats and big-win broadcasts.
 * Order on settle: the stake is closed in the ledger first, then the payout is deposited, so a crash can never pay
 * twice; a deposit that fails becomes money owed (paid on the next join). Main thread only.
 */
public final class Bank {

    private final BambooCasino plugin;
    private final Ledger ledger;

    public Bank(BambooCasino plugin, Ledger ledger) {
        this.plugin = plugin;
        this.ledger = ledger;
    }

    public Ledger ledger() {
        return ledger;
    }

    public Currency currency(String id) {
        return BambooCore.get().currencies().get(id);
    }

    /** {@code "$1,500"} in the game's currency, or the plain number if the currency is unknown. */
    public String format(String currencyId, double amount) {
        Currency c = currency(currencyId);
        return c == null ? Numbers.format(amount) : c.format(amount);
    }

    public double balance(Player player, String currencyId) {
        Currency c = currency(currencyId);
        return c == null || !c.isAvailable() ? 0 : c.balance(player);
    }

    /** Bet amount as the currency counts it (rounded up for whole-number currencies). */
    public double normalize(String currencyId, double amount) {
        Currency c = currency(currencyId);
        return c == null ? amount : c.normalize(amount);
    }

    /**
     * Takes a bet. Tells the player why when it can't (limits, unavailable currency, not enough money).
     *
     * @param table stats key: the game id, or {@code slots:<machine>}
     * @return the stake, or null if nothing was taken
     */
    public Stake take(Player player, Game game, String table, GameSettings settings, double amount) {
        Currency c = currency(settings.currency());
        if (c == null || !c.isAvailable()) {
            plugin.messages().send(player, "bet.currency-unavailable", "currency", settings.currency());
            return null;
        }
        double bet = c.normalize(amount);
        if (bet + 1e-9 < settings.minBet() || bet - 1e-9 > settings.maxBet()) {
            plugin.messages().send(player, "bet.limits", "min", c.format(settings.minBet()), "max", c.format(settings.maxBet()));
            return null;
        }
        if (!withdraw(player, c, bet)) return null;
        Stake s = new Stake(UUID.randomUUID().toString(), player.getUniqueId(), player.getName(), game, table, c.id(), bet);
        ledger.open(s);
        return s;
    }

    /** Adds to a running stake (blackjack double and split). Limits are not checked again, like at a real table. */
    public boolean raise(Player player, Stake stake, double extra) {
        if (stake.settled()) return false;
        Currency c = currency(stake.currency());
        if (c == null || !c.isAvailable()) {
            plugin.messages().send(player, "bet.currency-unavailable", "currency", stake.currency());
            return false;
        }
        double amount = c.normalize(extra);
        if (!withdraw(player, c, amount)) return false;
        stake.add(amount);
        ledger.update(stake);
        return true;
    }

    private boolean withdraw(Player player, Currency c, double amount) {
        Transactions.Result r = Transactions.charge(player, Price.of(new Cost(c.id(), amount)), BambooCore.get().currencies());
        if (!r.ok()) {
            Transactions.notify(player, r, BambooCore.get().currencies());
            return false;
        }
        return true;
    }

    /**
     * Ends a round: records it, pays {@code payout} (rounded down to what the currency can pay) and announces big wins.
     * Safe to call twice: the second call does nothing.
     *
     * @return what was actually paid
     */
    public double settle(Stake stake, double payout) {
        if (stake.settled()) return 0;
        stake.markSettled();
        ledger.close(stake);
        Currency c = currency(stake.currency());
        double paid = round(c, payout);
        if (paid > 0) deposit(stake.player(), stake.currency(), paid, stake.table());
        plugin.stats().record(stake.player(), stake.playerName(), stake.table(), stake.currency(), stake.amount(), paid);
        announce(stake, paid);
        return paid;
    }

    /** Gives a stake back without counting the round (cancelled coinflip, plugin shutting down before the round started). */
    public void refund(Stake stake) {
        if (stake.settled()) return;
        stake.markSettled();
        ledger.close(stake);
        deposit(stake.player(), stake.currency(), stake.amount(), "refund:" + stake.table());
    }

    /** Pays now if possible, otherwise records the money as owed. */
    private void deposit(UUID playerId, String currencyId, double amount, String reason) {
        Player online = Bukkit.getPlayer(playerId);
        Currency c = currency(currencyId);
        boolean ok = false;
        if (online != null && c != null && c.isAvailable()) {
            try {
                ok = c.deposit(online, amount);
            } catch (RuntimeException e) {
                plugin.getLogger().log(Level.SEVERE, "Currency '" + currencyId + "' threw while paying " + online.getName(), e);
            }
        }
        if (!ok) {
            ledger.owe(playerId, currencyId, amount, reason);
            if (online != null) plugin.messages().send(online, "bet.payout-delayed", "amount", format(currencyId, amount));
        }
    }

    /** Pays what a player is owed (on join). Entries whose currency is still unavailable wait for the next join. */
    public void payOwed(Player player) {
        for (Ledger.Owed o : ledger.owedTo(player.getUniqueId())) {
            Currency c = currency(o.currency());
            if (c == null || !c.isAvailable()) continue;
            boolean ok;
            try {
                ok = c.deposit(player, o.amount());
            } catch (RuntimeException e) {
                plugin.getLogger().log(Level.SEVERE, "Currency '" + o.currency() + "' threw while paying owed money", e);
                ok = false;
            }
            if (!ok) continue;
            ledger.paid(player.getUniqueId(), o.id());
            String key = o.reason().startsWith("refund:") ? "bet.refunded" : "bet.owed-paid";
            plugin.messages().send(player, key, "amount", c.format(o.amount()));
        }
    }

    private static double round(Currency c, double amount) {
        if (amount <= 0 || !Double.isFinite(amount)) return 0;
        if (c != null && c.isWholeNumber()) return Math.floor(amount + 1e-9);
        return Math.floor(amount * 100 + 1e-6) / 100;
    }

    private void announce(Stake stake, double paid) {
        CasinoSettings.Broadcast b = plugin.settings().broadcast();
        if (!b.enabled() || paid <= 0 || stake.amount() <= 0) return;
        double multiplier = paid / stake.amount();
        if (multiplier + 1e-9 < b.minMultiplier() || paid + 1e-9 < b.minAmount()) return;
        broadcast("broadcast.big-win", "player", stake.playerName(), "amount", format(stake.currency(), paid),
                "game", plugin.tableName(stake.table()), "multiplier", Numbers.format(multiplier));
    }

    public void broadcast(String key, Object... placeholders) {
        for (Player p : Bukkit.getOnlinePlayers()) plugin.messages().send(p, key, placeholders);
    }
}
