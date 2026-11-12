package it.bamboo.core.economy.builtin;

import it.bamboo.core.economy.CurrencyStyle;
import it.bamboo.core.economy.StyledCurrency;
import org.bukkit.entity.Player;

/** Pay with raw XP points (exact, computed from level and bar progress). */
public final class ExpPointsCurrency extends StyledCurrency {

    public ExpPointsCurrency(CurrencyStyle style) {
        super("exp_points", style);
    }

    @Override
    public boolean isAvailable() {
        return true;
    }

    @Override
    public boolean isWholeNumber() {
        return true;
    }

    @Override
    public double balance(Player player) {
        return ExpMath.total(player);
    }

    @Override
    public boolean withdraw(Player player, double amount) {
        long n = (long) normalize(amount);
        if (n <= 0) return true;
        long total = ExpMath.total(player);
        if (total < n) return false;
        ExpMath.setTotal(player, total - n);
        return true;
    }

    @Override
    public boolean deposit(Player player, double amount) {
        long n = (long) normalize(amount);
        if (n <= 0) return true;
        ExpMath.setTotal(player, ExpMath.total(player) + n);
        return true;
    }
}
