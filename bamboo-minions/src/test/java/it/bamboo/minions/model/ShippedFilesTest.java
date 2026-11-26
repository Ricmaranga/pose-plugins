package it.bamboo.minions.model;

import it.bamboo.minions.MinionsSettings;
import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The files in the jar load without a single warning, and make sense together. */
class ShippedFilesTest {

    private static YamlConfiguration load(String name) throws Exception {
        try (InputStream in = ShippedFilesTest.class.getResourceAsStream("/" + name)) {
            assertNotNull(in, name);
            return YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8));
        }
    }

    /** A logger that remembers its warnings. */
    private static Logger recording(List<String> warnings) {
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
        return log;
    }

    @Test
    void everyShippedTypeAndTierLoads() throws Exception {
        List<String> warnings = new ArrayList<>();
        MinionCatalog catalog = MinionCatalog.read(load("minions.yml"), recording(warnings));
        assertEquals(List.of(), warnings);
        assertEquals(10, catalog.types().size());
        assertEquals(10, catalog.maxTier());
        for (MinionType t : catalog.types()) {
            assertNotNull(t.price(), t.id() + " is in the shop");
            assertFalse(t.drops().isEmpty(), t.id());
        }
        Tier previous = null;
        for (Tier t : catalog.tiers()) {
            if (previous != null) {
                assertTrue(t.seconds() < previous.seconds(), "tier " + t.level() + " is faster");
                assertTrue(t.storage() > previous.storage(), "tier " + t.level() + " holds more");
                assertFalse(t.cost().isFree(), "tier " + t.level() + " costs something");
            }
            previous = t;
        }
        for (String id : List.of("wheat", "carrot", "potato", "beetroot", "melon", "pumpkin")) {
            assertEquals(java.util.Set.of(Material.FARMLAND), catalog.type(id).soil(), id + " farms only on farmland that is there");
        }
        assertEquals("nether_wart", catalog.type("NETHER_WART").id(), "ids ignore case");
        assertNull(catalog.type("diamond"));
        assertEquals(catalog.tier(10), catalog.tier(99), "a tier that is gone falls back to the highest");
    }

    @Test
    void everyDropHasASellPriceAndTheSettingsLoad() throws Exception {
        List<String> warnings = new ArrayList<>();
        Logger log = recording(warnings);
        MinionsSettings s = MinionsSettings.load(load("config.yml"), log);
        MinionCatalog catalog = MinionCatalog.read(load("minions.yml"), log);
        assertEquals(List.of(), warnings);
        for (MinionType t : catalog.types()) {
            for (Drop d : t.drops()) assertTrue(s.price(d.item()) > 0, d.item() + " (" + t.id() + ") can be sold");
        }
        assertEquals(2, s.radius());
        assertTrue(s.needsWater());
        assertEquals(24 * 3_600_000L, s.maxAwayMs());
        assertEquals(2, s.fertilizers().size());
        assertEquals(Material.BONE_BLOCK, s.fertilizerList().get(0).item(), "strongest first");
        assertFalse(s.autoSellPrice().isFree());
        assertEquals(0.9, s.autoSellRate(), 1e-9);
        assertFalse(s.autoSmeltPrice().isFree());
        assertFalse(s.autoBlockPrice().isFree());
        assertTrue(s.filterPrice().isFree(), "the item filter is free by default");
        assertEquals(Material.BAKED_POTATO, s.recipes().smelt().get(Material.POTATO));
        assertEquals(Material.GREEN_DYE, s.recipes().smelt().get(Material.CACTUS));
        assertEquals(new Recipes.Compact(Material.HAY_BLOCK, 9), s.recipes().blocks().get(Material.WHEAT));
        assertEquals(3, s.recipes().blocks().size());
        // Everything the upgrades make can be sold.
        for (Material made : List.of(Material.BAKED_POTATO, Material.GREEN_DYE, Material.HAY_BLOCK, Material.MELON, Material.NETHER_WART_BLOCK)) {
            assertTrue(s.price(made) > 0, made + " has a price");
        }
        // Which crops each upgrade helps (the menu doesn't sell one that does nothing).
        assertEquals(1, s.recipes().smeltsFor(catalog.type("potato").drops()).size());
        assertTrue(s.recipes().smeltsFor(catalog.type("wheat").drops()).isEmpty());
        assertEquals(1, s.recipes().blocksFor(catalog.type("melon").drops(), false).size());
        assertTrue(s.recipes().blocksFor(catalog.type("carrot").drops(), true).isEmpty());
    }

    @Test
    void brokenEntriesAreSkippedNotFatal() throws Exception {
        YamlConfiguration y = new YamlConfiguration();
        y.loadFromString("""
                types:
                  good:
                    crop: WHEAT
                    drops: [{item: WHEAT, amount: 1-2}]
                  no-crop:
                    crop: NOT_A_BLOCK
                    drops: [{item: WHEAT, amount: 1}]
                  no-drops:
                    crop: CARROTS
                    drops: [{item: NOPE, amount: 1}, {item: CARROT, amount: lots}]
                tiers:
                  5: {seconds: 20, storage: 300}
                  1: {seconds: 40, storage: 100}
                  x: {seconds: 1}
                """);
        List<String> warnings = new ArrayList<>();
        MinionCatalog c = MinionCatalog.read(y, recording(warnings));
        assertEquals(1, c.types().size());
        MinionType good = c.type("good");
        assertEquals("&fGood Minion", good.name());
        assertEquals(Material.WHEAT, good.icon(), "the first drop");
        assertNull(good.price(), "no price: not in the shop");
        assertEquals(2, c.maxTier(), "numbered in order, gaps closed");
        assertEquals(40, c.tier(1).seconds(), 1e-9);
        assertEquals(20, c.tier(2).seconds(), 1e-9);
        assertTrue(warnings.size() >= 4, warnings.toString());
    }

    @Test
    void upgradeProductsGetAPriceWhenTheListHasNone() throws Exception {
        YamlConfiguration y = new YamlConfiguration();
        y.loadFromString("""
                sell:
                  prices:
                    WHEAT: 1.5
                    POTATO: 1.2
                auto-smelt:
                  items:
                    POTATO: BAKED_POTATO
                    CACTUS: none
                auto-block:
                  items:
                    WHEAT: HAY_BLOCK
                    NETHER_WART: none
                    MELON_SLICE: NOT_A_BLOCK
                """);
        List<String> warnings = new ArrayList<>();
        MinionsSettings s = MinionsSettings.load(y, recording(warnings));
        assertEquals(1.2, s.price(Material.BAKED_POTATO), 1e-9, "like the raw potato");
        assertEquals(13.5, s.price(Material.HAY_BLOCK), 1e-9, "9 wheat");
        assertEquals(1, s.recipes().smelt().size(), "none turns one off");
        assertEquals(1, s.recipes().blocks().size());
        assertEquals(1, warnings.size(), warnings.toString());
    }
}
