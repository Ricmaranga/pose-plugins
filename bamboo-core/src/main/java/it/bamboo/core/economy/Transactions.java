package it.bamboo.core.economy;

import it.bamboo.core.BambooCore;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.logging.Level;

/**
 * Fail-first payments across any number of currencies.
 * <ol>
 *     <li>{@link #check}: every currency exists, is available, and the player can afford it.</li>
 *     <li>{@link #charge}: withdraw each currency; if one fails half-way, everything already taken is refunded.</li>
 *     <li>{@link #purchase}: charge, then run the state change; if it fails or throws, refund.</li>
 * </ol>
 * So a player is never charged without receiving the thing, and never receives it without paying.
 */
public final class Transactions {

    public enum Status {SUCCESS, CURRENCY_UNAVAILABLE, INSUFFICIENT_FUNDS, FAILED}

    /** Outcome; {@code cost} is the cost that failed (null on success). */
    public record Result(Status status, Cost cost) {
        public static final Result OK = new Result(Status.SUCCESS, null);

        public boolean ok() {
            return status == Status.SUCCESS;
        }
    }

    private Transactions() {
    }

    public static Result check(Player player, Price price, CurrencyRegistry registry) {
        for (Map.Entry<String, Double> e : price.totals().entrySet()) {
            Currency c = registry.get(e.getKey());
            Cost cost = new Cost(e.getKey(), e.getValue());
            if (c == null || !c.isAvailable()) return new Result(Status.CURRENCY_UNAVAILABLE, cost);
            if (!c.has(player, c.normalize(e.getValue()))) return new Result(Status.INSUFFICIENT_FUNDS, cost);
        }
        return Result.OK;
    }

    public static Result charge(Player player, Price price, CurrencyRegistry registry) {
        if (price.isFree()) return Result.OK;
        Result pre = check(player, price, registry);
        if (!pre.ok()) return pre;
        List<Cost> taken = new ArrayList<>();
        for (Map.Entry<String, Double> e : price.totals().entrySet()) {
            Currency c = registry.get(e.getKey());
            double amount = c.normalize(e.getValue());
            boolean success;
            try {
                success = c.withdraw(player, amount);
            } catch (RuntimeException ex) {
                BambooCore.get().getLogger().log(Level.SEVERE, "Currency '" + c.id() + "' threw while withdrawing", ex);
                success = false;
            }
            if (!success) {
                refund(player, Price.of(taken), registry);
                return new Result(Status.FAILED, new Cost(e.getKey(), e.getValue()));
            }
            taken.add(new Cost(e.getKey(), amount));
        }
        return Result.OK;
    }

    /** Gives back every cost of {@code price}. Failures are logged (an admin must fix them by hand). */
    public static void refund(Player player, Price price, CurrencyRegistry registry) {
        for (Map.Entry<String, Double> e : price.totals().entrySet()) {
            Currency c = registry.get(e.getKey());
            boolean ok = false;
            try {
                ok = c != null && c.deposit(player, c.normalize(e.getValue()));
            } catch (RuntimeException ex) {
                BambooCore.get().getLogger().log(Level.SEVERE, "Currency '" + e.getKey() + "' threw while refunding", ex);
            }
            if (!ok) {
                BambooCore.get().getLogger().severe("REFUND FAILED: " + player.getName() + " (" + player.getUniqueId() + ") is owed "
                        + e.getValue() + " " + e.getKey() + ". Please refund manually.");
            }
        }
    }

    /**
     * Charges {@code price}, then runs {@code action}. If the action returns false or throws, the payment is refunded.
     */
    public static Result purchase(Player player, Price price, CurrencyRegistry registry, BooleanSupplier action) {
        Result paid = charge(player, price, registry);
        if (!paid.ok()) return paid;
        boolean done;
        try {
            done = action.getAsBoolean();
        } catch (RuntimeException ex) {
            BambooCore.get().getLogger().log(Level.SEVERE, "Purchase action failed for " + player.getName() + "; refunding", ex);
            done = false;
        }
        if (!done) {
            refund(player, price, registry);
            return new Result(Status.FAILED, null);
        }
        return Result.OK;
    }

    /** Sends the matching BambooCore message for a failed result (no-op on success). */
    public static void notify(Player player, Result result, CurrencyRegistry registry) {
        if (result.ok()) return;
        var messages = BambooCore.get().messages();
        Cost cost = result.cost();
        switch (result.status()) {
            case CURRENCY_UNAVAILABLE -> messages.send(player, "economy.currency-unavailable", "currency", cost == null ? "?" : cost.currency());
            case INSUFFICIENT_FUNDS -> {
                Currency c = registry.get(cost.currency());
                String amount = c == null ? String.valueOf(cost.amount()) : c.format(c.normalize(cost.amount()));
                String balance = c == null ? "?" : c.format(c.balance(player));
                messages.send(player, "economy.insufficient", "amount", amount, "balance", balance);
            }
            default -> messages.send(player, "economy.failed");
        }
    }
}
