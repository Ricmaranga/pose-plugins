package it.bamboo.core.economy.builtin;

import it.bamboo.core.economy.CurrencyStyle;
import it.bamboo.core.economy.StyledCurrency;
import org.bukkit.entity.Player;

/** Pay with XP levels (like enchanting). The progress inside the current level is kept. */
public final class ExpLevelCurrency extends StyledCurrency {

    public ExpLevelCurrency(CurrencyStyle style) {
        super("exp_levels", style);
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
        return player.getLevel();
    }

    @Override
    public boolean withdraw(Player player, double amount) {
        int n = (int) normalize(amount);
        if (n <= 0) return true;
        if (player.getLevel() < n) return false;
        player.giveExpLevels(-n);
        return true;
    }

    @Override
    public boolean deposit(Player player, double amount) {
        int n = (int) Math.min(Integer.MAX_VALUE, normalize(amount));
        if (n > 0) player.giveExpLevels(n);
        return true;
    }
}
