package it.bamboo.spawners.config;

import org.bukkit.Material;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EssentialsWorthTest {

    @Test
    void readsEssentialsNamesDataValuesAndUnderscoreNames() throws InvalidConfigurationException {
        YamlConfiguration y = new YamlConfiguration();
        y.loadFromString("""
                worth:
                  rottenflesh: 2
                  ironingot: 8.5
                  whitewool:
                    '0': 3
                  bone:
                    '*': 1.25
                  GOLD_NUGGET: 0.5
                  diamond: 0
                  notanitem: 99
                """);
        Map<Material, Double> prices = EssentialsWorth.parse(y);

        assertEquals(2.0, prices.get(Material.ROTTEN_FLESH));
        assertEquals(8.5, prices.get(Material.IRON_INGOT));
        assertEquals(3.0, prices.get(Material.WHITE_WOOL));
        assertEquals(1.25, prices.get(Material.BONE));
        assertEquals(0.5, prices.get(Material.GOLD_NUGGET));
        assertFalse(prices.containsKey(Material.DIAMOND), "0 means not sellable");
        assertEquals(5, prices.size());
    }

    @Test
    void missingWorthSectionMeansNoPrices() throws InvalidConfigurationException {
        YamlConfiguration y = new YamlConfiguration();
        y.loadFromString("something: else\n");
        assertTrue(EssentialsWorth.parse(y).isEmpty());
    }
}
