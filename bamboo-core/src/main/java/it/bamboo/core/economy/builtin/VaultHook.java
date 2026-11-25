package it.bamboo.core.economy.builtin;

import it.bamboo.core.economy.Currency;
import it.bamboo.core.economy.CurrencyStyle;

/**
 * Isolates every reference to Vault classes.
 * <p>
 * Why a separate class: if Vault is not installed, merely verifying a class that mentions {@code Economy}
 * can throw {@code NoClassDefFoundError}. Callers check {@link #isPresent()} first and only then touch
 * {@link #create}, so the JVM never needs the Vault classes on servers without Vault.
 */
public final class VaultHook {

    private VaultHook() {
    }

    public static boolean isPresent() {
        try {
            Class.forName("net.milkbowl.vault.economy.Economy", false, VaultHook.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException | LinkageError e) {
            return false;
        }
    }

    public static Currency create(CurrencyStyle style, boolean useEconomyFormat) {
        return new VaultCurrency(style, useEconomyFormat);
    }

    /** Drops the cached economy provider (call when Bukkit services change). */
    public static void invalidate(Currency currency) {
        if (currency instanceof VaultCurrency v) v.invalidate();
    }

    /** The economy plugin behind the {@code vault} currency, e.g. "EssentialsX Economy"; null if there is none. */
    public static String providerName(Currency currency) {
        return currency instanceof VaultCurrency v ? v.providerName() : null;
    }
}
