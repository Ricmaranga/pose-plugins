package it.bamboo.minions.service;

import it.bamboo.minions.MinionsSettings;
import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Sell prices from Essentials' worth.yml, with config.yml's list for what it doesn't price. */
class SellPricesTest {

    private final List<String> warnings = new ArrayList<>();

    private MinionsSettings settings(String priceSource) throws Exception {
        YamlConfiguration c;
        try (InputStream in = SellPricesTest.class.getResourceAsStream("/config.yml")) {
            c = YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8));
        }
        if (priceSource != null) c.set("sell.source", priceSource);
        Logger log = Logger.getAnonymousLogger();
        log.setUseParentHandlers(false);
        log.addHandler(new Handler() {
            @Override
            public void publish(LogRecord r) {
                warnings.add(r.getMessage());
            }

            @Override
            public void flush() {
            }

            @Override
            public void close() {
            }
        });
        return MinionsSettings.load(c, log);
    }

    /** Essentials with these prices in its worth.yml. */
    private static SellPrices withWorth(MinionsSettings s, Map<Material, Double> worth, boolean installed) {
        return new SellPrices(s, m -> worth.getOrDefault(m, 0.0), () -> installed);
    }

    @Test
    void worthYmlWinsAndTheConfigFillsTheGaps() throws Exception {
        MinionsSettings s = settings(null);
        assertEquals(MinionsSettings.PriceSource.BOTH, s.priceSource(), "the shipped default");
        Map<Material, Double> worth = new EnumMap<>(Material.class);
        worth.put(Material.WHEAT, 5.0);
        SellPrices p = withWorth(s, worth, true);
        assertTrue(p.fromEssentials());
        assertEquals(5.0, p.price(Material.WHEAT), 1e-9, "worth.yml");
        assertEquals(45.0, p.price(Material.HAY_BLOCK), 1e-9, "a hay bale sells like the 9 wheat in it, at the worth.yml price");
        assertEquals(1.2, p.price(Material.POTATO), 1e-9, "not in worth.yml: config.yml");
        assertEquals(1.5, p.price(Material.BAKED_POTATO), 1e-9, "worth.yml has neither: config.yml's own price");
        assertEquals(0.0, p.price(Material.DIAMOND), 1e-9, "no price anywhere");

        worth.put(Material.HAY_BLOCK, 20.0);
        worth.put(Material.POTATO, 2.0);
        assertEquals(20.0, p.price(Material.HAY_BLOCK), 1e-9, "worth.yml's own price for the block");
        assertEquals(2.0, p.price(Material.BAKED_POTATO), 1e-9, "sells like the potato it was");
        assertEquals(List.of(), warnings);
    }

    @Test
    void essentialsOnlySellsWhatWorthYmlPrices() throws Exception {
        SellPrices p = withWorth(settings("essentials"), Map.of(Material.WHEAT, 5.0), true);
        assertEquals(5.0, p.price(Material.WHEAT), 1e-9);
        assertEquals(45.0, p.price(Material.HAY_BLOCK), 1e-9, "made of what worth.yml prices");
        assertEquals(0.0, p.price(Material.POTATO), 1e-9, "not in worth.yml: can't be sold");
    }

    @Test
    void withoutWorthYmlOrSetToBbminionsItIsTheConfigList() throws Exception {
        Map<Material, Double> none = Map.of();
        SellPrices noFile = withWorth(settings("both"), none, false);
        assertFalse(noFile.fromEssentials());
        assertEquals(1.5, noFile.price(Material.WHEAT), 1e-9);
        assertEquals(13.5, noFile.price(Material.HAY_BLOCK), 1e-9);

        SellPrices own = withWorth(settings("bbminions"), Map.of(Material.WHEAT, 5.0), true);
        assertFalse(own.fromEssentials(), "bbminions: worth.yml is never used");
        assertEquals(1.5, own.price(Material.WHEAT), 1e-9);
        assertEquals(MinionsSettings.PriceSource.BBMINIONS, settings("config").priceSource(), "config means the same");
        assertEquals(MinionsSettings.PriceSource.ESSENTIALS, settings("ESSENTIALS").priceSource(), "any case");
        assertEquals(List.of(), warnings);
    }

    @Test
    void anUnknownSourceIsBothWithAWarning() throws Exception {
        assertEquals(MinionsSettings.PriceSource.BOTH, settings("shopgui").priceSource());
        assertEquals(1, warnings.size());
        assertTrue(warnings.get(0).contains("sell.source"), warnings.get(0));
    }
}
