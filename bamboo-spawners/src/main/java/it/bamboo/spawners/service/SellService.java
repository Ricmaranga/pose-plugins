package it.bamboo.spawners.service;

import it.bamboo.core.BambooCore;
import it.bamboo.core.economy.Currency;
import it.bamboo.spawners.BambooSpawners;
import it.bamboo.spawners.config.SellConfig;
import it.bamboo.spawners.model.SpawnerData;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Selling virtual-storage loot. Items are removed first and put back if the deposit fails, so a broken economy
 * plugin can never make items disappear or pay without removing items.
 */
public final class SellService {

    public record Result(boolean ok, String messageKey, long items, double total) {
    }

    private final BambooSpawners plugin;

    public SellService(BambooSpawners plugin) {
        this.plugin = plugin;
    }

    /** Value of {@code amount} of {@code material} for this player (multiplier included). */
    public double value(Player p, Material material, long amount) {
        SellConfig cfg = plugin.sell();
        return cfg.price(material) * amount * cfg.multiplier(p);
    }

    /**
     * Value of everything stored in {@code d} at the base prices, without permission multipliers
     * (for things every player sees the same way, like the hologram).
     */
    public double storedValue(SpawnerData d) {
        SellConfig cfg = plugin.sell();
        double total = 0;
        for (Map.Entry<Material, Long> e : d.storage().snapshot().entrySet()) total += cfg.price(e.getKey()) * e.getValue();
        return total;
    }

    public Result sellAll(Player p, SpawnerData d) {
        Map<Material, Long> sellable = new LinkedHashMap<>();
        for (Map.Entry<Material, Long> e : d.storage().snapshot().entrySet()) {
            if (plugin.sell().price(e.getKey()) > 0) sellable.put(e.getKey(), e.getValue());
        }
        return sell(p, d, sellable);
    }

    public Result sellOne(Player p, SpawnerData d, Material material) {
        long amount = d.storage().amount(material);
        if (amount <= 0 || plugin.sell().price(material) <= 0) return new Result(false, "sell.nothing", 0, 0);
        return sell(p, d, Map.of(material, amount));
    }

    private Result sell(Player p, SpawnerData d, Map<Material, Long> what) {
        SellConfig cfg = plugin.sell();
        if (!cfg.enabled()) return new Result(false, "sell.disabled", 0, 0);
        Currency currency = BambooCore.get().currencies().get(cfg.currency());
        if (currency == null || !currency.isAvailable()) return new Result(false, "sell.currency-unavailable", 0, 0);
        if (what.isEmpty()) return new Result(false, "sell.nothing", 0, 0);

        double multiplier = cfg.multiplier(p);
        double total = 0;
        long count = 0;
        Map<Material, Long> removed = new LinkedHashMap<>();
        for (Map.Entry<Material, Long> e : what.entrySet()) {
            long taken = d.storage().take(e.getKey(), e.getValue());
            if (taken <= 0) continue;
            removed.put(e.getKey(), taken);
            total += cfg.price(e.getKey()) * taken * multiplier;
            count += taken;
        }
        if (count == 0) return new Result(false, "sell.nothing", 0, 0);
        double payout = currency.isWholeNumber() ? Math.floor(total) : total;
        boolean paid;
        try {
            paid = payout <= 0 || currency.deposit(p, payout);
        } catch (RuntimeException ex) {
            paid = false;
        }
        if (!paid) {
            for (Map.Entry<Material, Long> e : removed.entrySet()) d.storage().forceSet(e.getKey(), d.storage().amount(e.getKey()) + e.getValue());
            return new Result(false, "sell.failed", 0, 0);
        }
        d.markDirty();
        plugin.views().now(d);
        return new Result(true, "sell.sold", count, payout);
    }
}
