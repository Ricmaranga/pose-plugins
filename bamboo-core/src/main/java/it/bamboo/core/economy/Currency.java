package it.bamboo.core.economy;

import org.bukkit.Material;
import org.bukkit.entity.Player;

/**
 * Anything a player can pay with.
 * <p>
 * Built-in: {@code vault}, {@code exp_levels}, {@code exp_points}, {@code playerpoints}, {@code item:<key>}.
 * Other plugins can add their own with {@link CurrencyRegistry#register(org.bukkit.plugin.Plugin, Currency)};
 * every price in every Bamboo plugin can then use it just by writing its id in the config.
 * <p>
 * All methods are called on the main thread.
 */
public interface Currency {

    /** Lower-case id used in configs, e.g. {@code "vault"} or {@code "item:diamond"}. */
    String id();

    /** True if the currency can be used right now (e.g. an economy plugin is registered with Vault). */
    boolean isAvailable();

    /** True for currencies that only work with integers (XP levels, items, points). Amounts are rounded up. */
    boolean isWholeNumber();

    double balance(Player player);

    /** @return true if the full amount was taken. Must not take a partial amount. */
    boolean withdraw(Player player, double amount);

    /** @return true if the full amount was given. */
    boolean deposit(Player player, double amount);

    /** Formatted amount for players, e.g. {@code "$5,000"} or {@code "30 Levels"}. Colour codes allowed. */
    String format(double amount);

    /** Name shown in admin menus, e.g. "Vault money". */
    String displayName();

    /** Icon for GUIs (currency picker, price editor). */
    Material icon();

    default boolean has(Player player, double amount) {
        return balance(player) + 1e-9 >= amount;
    }

    /** Applies {@link #isWholeNumber()} rounding (always up, so a price is never undercharged). */
    default double normalize(double amount) {
        if (amount <= 0 || !Double.isFinite(amount)) return 0;
        return isWholeNumber() ? Math.ceil(amount - 1e-9) : amount;
    }
}
