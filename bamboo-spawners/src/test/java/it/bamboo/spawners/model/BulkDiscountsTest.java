package it.bamboo.spawners.model;

import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BulkDiscountsTest {

    private static final BulkDiscounts TIERS = new BulkDiscounts(List.of(
            new BulkDiscounts.Tier(16, 10), new BulkDiscounts.Tier(5, 5), new BulkDiscounts.Tier(64, 15)));

    @Test
    void bestTierReachedAppliesToTheWholePurchase() {
        assertNull(TIERS.forQuantity(1));
        assertNull(TIERS.forQuantity(4));
        assertEquals(5, TIERS.forQuantity(5).percent());
        assertEquals(10, TIERS.forQuantity(20).percent());
        assertEquals(15, TIERS.forQuantity(64).percent());
        assertEquals(0.9, TIERS.factor(20), 1e-9);
        assertEquals(1.0, TIERS.factor(1), 1e-9);
    }

    @Test
    void nextTierIsTheNextBetterOne() {
        assertEquals(5, TIERS.next(1).min());
        assertEquals(16, TIERS.next(5).min());
        assertNull(TIERS.next(64));
        // a higher quantity with a smaller discount is never suggested, and never lowers the discount
        BulkDiscounts odd = new BulkDiscounts(List.of(new BulkDiscounts.Tier(5, 20), new BulkDiscounts.Tier(10, 5)));
        assertNull(odd.next(5));
        assertEquals(20, odd.forQuantity(12).percent());
    }

    @Test
    void tiersAreSortedUniqueAndClamped() {
        BulkDiscounts d = new BulkDiscounts(List.of(
                new BulkDiscounts.Tier(1, 50), new BulkDiscounts.Tier(8, 150), new BulkDiscounts.Tier(8, 12.5)));
        assertEquals(List.of(new BulkDiscounts.Tier(2, 50), new BulkDiscounts.Tier(8, 12.5)), d.tiers());
        assertEquals(100, new BulkDiscounts.Tier(3, 150).percent());
        assertEquals(0, new BulkDiscounts.Tier(3, -5).percent());
    }

    @Test
    void editsReturnNewLists() {
        BulkDiscounts d = TIERS.with(new BulkDiscounts.Tier(16, 12)).without(64).moved(5, 8);
        assertEquals(List.of(new BulkDiscounts.Tier(8, 5), new BulkDiscounts.Tier(16, 12)), d.tiers());
        assertEquals(3, TIERS.tiers().size());
    }

    @Test
    void yamlRoundTripAndMissingVersusEmpty() throws InvalidConfigurationException {
        YamlConfiguration y = new YamlConfiguration();
        TIERS.save(y, "bulk-discounts");
        new BulkDiscounts(List.of(new BulkDiscounts.Tier(3, 2.5))).save(y, "entry.bulk-discounts");
        YamlConfiguration back = new YamlConfiguration();
        back.loadFromString(y.saveToString());

        assertEquals(TIERS, BulkDiscounts.load(back, "bulk-discounts"));
        assertEquals(2.5, BulkDiscounts.load(back.getConfigurationSection("entry"), "bulk-discounts").tiers().get(0).percent());
        assertTrue(y.saveToString().contains("percent: 10\n"), "whole percents are written without .0");

        back.loadFromString("own: []\n");
        assertNull(BulkDiscounts.load(back, "missing"), "missing = use the shop's list");
        assertTrue(BulkDiscounts.load(back, "own").isEmpty(), "[] = no discount");
    }

    @Test
    void percentTextDropsUselessDecimals() {
        assertEquals("10", BulkDiscounts.percentText(10));
        assertEquals("12.5", BulkDiscounts.percentText(12.5));
    }
}
