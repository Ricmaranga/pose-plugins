package it.bamboo.minions.service;

import it.bamboo.minions.MinionsSettings;
import it.bamboo.minions.model.Recipes;
import org.bukkit.Material;

import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.ToDoubleFunction;

/**
 * What one item sells for in minions ("Sell all" and auto-sell), by {@code sell.source}: EssentialsX's worth.yml
 * (what {@code /sell} pays) and/or {@code sell.prices}. What auto-smelt and auto-block make sells like what it is made
 * of when worth.yml prices that but not the product itself, so the upgrades never change what a harvest is worth.
 */
public final class SellPrices implements ToDoubleFunction<Material> {

    /** Recipes chain at most this deep (smelted, then packed). */
    private static final int MAX_DEPTH = 3;

    private final MinionsSettings settings;
    private final ToDoubleFunction<Material> worth;
    private final BooleanSupplier worthExists;

    /**
     * @param worth       worth.yml's price of one item (0 = not listed)
     * @param worthExists whether there is a worth.yml (EssentialsX installed)
     */
    public SellPrices(MinionsSettings settings, ToDoubleFunction<Material> worth, BooleanSupplier worthExists) {
        this.settings = settings;
        this.worth = worth;
        this.worthExists = worthExists;
    }

    /** Whether worth.yml prices anything here right now. */
    public boolean fromEssentials() {
        return settings.priceSource() != MinionsSettings.PriceSource.BBMINIONS && worthExists.getAsBoolean();
    }

    /** What one of this item sells for; 0 = it can't be sold. */
    public double price(Material item) {
        if (item == null) return 0;
        return switch (settings.priceSource()) {
            case BBMINIONS -> settings.price(item);
            case ESSENTIALS -> fromWorth(item, 0);
            case BOTH -> {
                double p = fromWorth(item, 0);
                yield p > 0 ? p : settings.price(item);
            }
        };
    }

    @Override
    public double applyAsDouble(Material item) {
        return price(item);
    }

    /** Its price in worth.yml, or what it is made of priced there (0: worth.yml has neither). */
    private double fromWorth(Material item, int depth) {
        double p = worth.applyAsDouble(item);
        if (p > 0 && Double.isFinite(p)) return p;
        if (depth >= MAX_DEPTH) return 0;
        Recipes r = settings.recipes();
        for (Map.Entry<Material, Material> e : r.smelt().entrySet()) {
            if (e.getValue() != item) continue;
            double raw = fromWorth(e.getKey(), depth + 1);
            if (raw > 0) return raw;
        }
        for (Map.Entry<Material, Recipes.Compact> e : r.blocks().entrySet()) {
            if (e.getValue().block() != item) continue;
            double one = fromWorth(e.getKey(), depth + 1);
            if (one > 0) return one * e.getValue().amount();
        }
        return 0;
    }
}
