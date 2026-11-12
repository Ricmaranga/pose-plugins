package it.bamboo.core.economy;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PriceTest {

    @Test
    void parsesListForm() {
        Price p = Price.fromConfig(List.of(
                Map.of("currency", "vault", "amount", 5000),
                Map.of("currency", "EXP_LEVELS", "amount", "10")));
        assertEquals(2, p.costs().size());
        assertEquals(new Cost("vault", 5000), p.costs().get(0));
        assertEquals(new Cost("exp_levels", 10), p.costs().get(1)); // ids are lower-cased
    }

    @Test
    void parsesMapAndNumberShorthand() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("vault", 100);
        map.put("item:diamond", 3);
        assertEquals(2, Price.fromConfig(map).costs().size());
        assertEquals(List.of(new Cost("vault", 250)), Price.fromConfig(250).costs());
    }

    @Test
    void emptyNullAndGarbageAreFree() {
        assertSame(Price.FREE, Price.fromConfig(null));
        assertSame(Price.FREE, Price.fromConfig(List.of()));
        assertSame(Price.FREE, Price.fromConfig("nonsense"));
        assertTrue(Price.fromConfig(List.of(Map.of("currency", "vault", "amount", -5))).isFree());
    }

    @Test
    void multiplyScalesEveryCost() {
        Price p = Price.of(new Cost("vault", 100), new Cost("exp_levels", 2)).multiply(5);
        assertEquals(500, p.costs().get(0).amount());
        assertEquals(10, p.costs().get(1).amount());
    }

    @Test
    void withReplacesSameCurrencyAndWithoutRemoves() {
        Price p = Price.of(new Cost("vault", 100)).with(new Cost("vault", 300)).with(new Cost("exp_points", 50));
        assertEquals(List.of(new Cost("vault", 300), new Cost("exp_points", 50)), p.costs());
        assertEquals(List.of(new Cost("exp_points", 50)), p.without("VAULT").costs());
    }

    @Test
    void totalsMergeDuplicateCurrencies() {
        Price p = Price.of(new Cost("vault", 100), new Cost("vault", 50));
        assertEquals(150.0, p.totals().get("vault"));
    }

    @Test
    void configRoundTrip() {
        Price p = Price.of(new Cost("vault", 5000), new Cost("vault2", 1.5));
        List<Map<String, Object>> saved = p.toConfig();
        assertEquals(5000L, saved.get(0).get("amount")); // whole numbers saved as integers
        assertEquals(p, Price.fromConfig(saved));
    }
}
