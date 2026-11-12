package it.bamboo.core.economy.builtin;

import it.bamboo.core.economy.CurrencyStyle;
import it.bamboo.core.economy.StyledCurrency;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.lang.reflect.Method;
import java.util.UUID;

/**
 * PlayerPoints (by Rosewood) through reflection, so BambooCore compiles and runs without it.
 * Methods are resolved once; if PlayerPoints is missing or changes its API, the currency reports unavailable.
 */
public final class PlayerPointsCurrency extends StyledCurrency {

    private volatile boolean resolved;
    private Object api;
    private Method look;
    private Method take;
    private Method give;

    public PlayerPointsCurrency(CurrencyStyle style) {
        super("playerpoints", style);
    }

    private void resolve() {
        if (resolved) return;
        synchronized (this) {
            if (resolved) return;
            try {
                if (Bukkit.getPluginManager().isPluginEnabled("PlayerPoints")) {
                    Class<?> main = Class.forName("org.black_ixx.playerpoints.PlayerPoints");
                    Object instance = main.getMethod("getInstance").invoke(null);
                    Object a = main.getMethod("getAPI").invoke(instance);
                    Class<?> apiClass = Class.forName("org.black_ixx.playerpoints.PlayerPointsAPI");
                    look = apiClass.getMethod("look", UUID.class);
                    take = apiClass.getMethod("take", UUID.class, int.class);
                    give = apiClass.getMethod("give", UUID.class, int.class);
                    api = a;
                }
            } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
                api = null;
            }
            resolved = true;
        }
    }

    /** Forces a new lookup (e.g. after PlayerPoints was reloaded). */
    public void reset() {
        resolved = false;
        api = null;
    }

    @Override
    public boolean isAvailable() {
        resolve();
        return api != null;
    }

    @Override
    public boolean isWholeNumber() {
        return true;
    }

    @Override
    public double balance(Player player) {
        resolve();
        if (api == null) return 0;
        try {
            Object r = look.invoke(api, player.getUniqueId());
            return r instanceof Number n ? n.doubleValue() : 0;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return 0;
        }
    }

    @Override
    public boolean withdraw(Player player, double amount) {
        int n = (int) Math.min(Integer.MAX_VALUE, normalize(amount));
        if (n <= 0) return true;
        resolve();
        if (api == null) return false;
        try {
            return Boolean.TRUE.equals(take.invoke(api, player.getUniqueId(), n));
        } catch (ReflectiveOperationException | RuntimeException e) {
            return false;
        }
    }

    @Override
    public boolean deposit(Player player, double amount) {
        int n = (int) Math.min(Integer.MAX_VALUE, normalize(amount));
        if (n <= 0) return true;
        resolve();
        if (api == null) return false;
        try {
            return Boolean.TRUE.equals(give.invoke(api, player.getUniqueId(), n));
        } catch (ReflectiveOperationException | RuntimeException e) {
            return false;
        }
    }
}
