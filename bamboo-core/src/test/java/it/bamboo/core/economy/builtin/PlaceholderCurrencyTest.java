package it.bamboo.core.economy.builtin;

import it.bamboo.core.economy.CurrencyStyle;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.logging.Logger;

import static it.bamboo.core.economy.builtin.PlaceholderCurrency.parseBalance;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class PlaceholderCurrencyTest {

    @Test
    void readsPlainAndDecoratedNumbers() {
        assertEquals(1234.0, parseBalance("1234"));
        assertEquals(1234.0, parseBalance("&e1,234 Tokens"));
        assertEquals(1234.5, parseBalance("§a$1,234.50"));
        assertEquals(-5.0, parseBalance("-5"));
        assertEquals(0.0, parseBalance("Gems: 0"));
    }

    @Test
    void readsSuffixesOnlyWhenGluedToTheNumber() {
        assertEquals(1500.0, parseBalance("1.5k"));
        assertEquals(2_000_000.0, parseBalance("$2M"));
        // "t" of "tokens" is not a trillion suffix
        assertEquals(12.0, parseBalance("12 tokens"));
        assertEquals(12.0, parseBalance("12tokens"));
    }

    @Test
    void readsENotation() {
        assertEquals(12_000_000.0, parseBalance("1.2E7"));
        assertEquals(0.05, parseBalance("5e-2"));
    }

    @Test
    void rejectsOutputWithoutABalance() {
        assertNull(parseBalance(null));
        assertNull(parseBalance(""));
        assertNull(parseBalance("none"));
        // the expansion is not installed: PlaceholderAPI leaves the placeholder as it is
        assertNull(parseBalance("%coinsengine_balance_raw_gems2%"));
    }

    @Test
    void commandAmountsHaveNoGroupingOrENotation() {
        assertEquals("1500000", currency(true).plain(1_500_000));
        assertEquals("12.5", currency(false).plain(12.5));
        assertEquals("0.1", currency(false).plain(0.1));
        assertEquals("20000000", currency(false).plain(2e7));
    }

    private static PlaceholderCurrency currency(boolean whole) {
        return new PlaceholderCurrency("test", new CurrencyStyle("Test", "Test", "Tests", "{amount}", Material.STONE),
                new PlaceholderCurrency.Settings("%test%", List.of("take"), List.of("give"), whole, true, ""),
                Logger.getLogger("test"));
    }
}
