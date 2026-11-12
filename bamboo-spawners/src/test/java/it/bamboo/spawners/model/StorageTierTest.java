package it.bamboo.spawners.model;

import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StorageTierTest {

    @Test
    void loadsSlotsAndRuleAndRoundTrips() throws InvalidConfigurationException {
        YamlConfiguration y = new YamlConfiguration();
        y.loadFromString("""
                t:
                  extra-slots: 27
                  enabled: false
                  availability: LOCKED
                  costs: 5000
                """);
        StorageTier t = StorageTier.load(2, y.getConfigurationSection("t"), 9);
        assertEquals(2, t.tier());
        assertEquals(27, t.extraSlots());
        assertFalse(t.rule().enabled());
        assertEquals(Availability.LOCKED, t.rule().availability());

        YamlConfiguration out = new YamlConfiguration();
        t.save(out.createSection("t"));
        assertEquals(t, StorageTier.load(2, out.getConfigurationSection("t"), 0));
    }

    @Test
    void missingSlotsKeepThePreviousTierAndValuesAreClamped() throws InvalidConfigurationException {
        YamlConfiguration y = new YamlConfiguration();
        y.loadFromString("t:\n  enabled: true\n");
        assertEquals(18, StorageTier.load(3, y.getConfigurationSection("t"), 18).extraSlots());
        assertEquals(0, new StorageTier(1, -5, null).extraSlots());
        assertEquals(StorageTier.MAX_EXTRA_SLOTS, new StorageTier(1, Integer.MAX_VALUE, null).extraSlots());
        assertTrue(new StorageTier(0, 9, null).rule().enabled(), "a missing rule is open");
        assertEquals(1, new StorageTier(0, 9, null).tier());
    }
}
