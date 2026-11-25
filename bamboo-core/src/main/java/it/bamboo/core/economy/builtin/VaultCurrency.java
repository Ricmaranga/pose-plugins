package it.bamboo.core.economy.builtin;

import it.bamboo.core.economy.CurrencyStyle;
import it.bamboo.core.economy.StyledCurrency;
import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.RegisteredServiceProvider;

/**
 * Vault (or VaultUnlocked) economy.
 * <p>
 * The provider is resolved lazily and cached; {@link #invalidate()} is called when services change, so it does
 * not matter whether the economy plugin (EssentialsX, CMI, ...) enables before or after BambooCore.
 * <p>
 * Only ever instantiated through {@link VaultHook}, after checking that the Vault classes exist.
 */
final class VaultCurrency extends StyledCurrency {

    private final boolean useEconomyFormat;
    private volatile Economy cached;

    VaultCurrency(CurrencyStyle style, boolean useEconomyFormat) {
        super("vault", style);
        this.useEconomyFormat = useEconomyFormat;
    }

    void invalidate() {
        cached = null;
    }

    String providerName() {
        Economy e = economy();
        try {
            return e == null ? null : e.getName();
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private Economy economy() {
        Economy e = cached;
        if (e == null) {
            RegisteredServiceProvider<Economy> rsp = Bukkit.getServicesManager().getRegistration(Economy.class);
            e = rsp == null ? null : rsp.getProvider();
            cached = e;
        }
        return e;
    }

    @Override
    public boolean isAvailable() {
        Economy e = economy();
        return e != null && e.isEnabled();
    }

    @Override
    public boolean isWholeNumber() {
        return false;
    }

    @Override
    public double balance(Player player) {
        Economy e = economy();
        return e == null ? 0 : e.getBalance(player);
    }

    @Override
    public boolean withdraw(Player player, double amount) {
        if (amount <= 0) return true;
        Economy e = economy();
        if (e == null) return false;
        EconomyResponse r = e.withdrawPlayer(player, amount);
        return r != null && r.transactionSuccess();
    }

    @Override
    public boolean deposit(Player player, double amount) {
        if (amount <= 0) return true;
        Economy e = economy();
        if (e == null) return false;
        EconomyResponse r = e.depositPlayer(player, amount);
        return r != null && r.transactionSuccess();
    }

    @Override
    public String format(double amount) {
        if (useEconomyFormat) {
            Economy e = economy();
            if (e != null) {
                try {
                    return e.format(amount);
                } catch (RuntimeException ignored) {
                    // some economy plugins throw in format(); use our own style instead
                }
            }
        }
        return super.format(amount);
    }
}
