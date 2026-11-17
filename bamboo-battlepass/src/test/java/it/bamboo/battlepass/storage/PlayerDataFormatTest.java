package it.bamboo.battlepass.storage;

import it.bamboo.battlepass.model.Lane;
import it.bamboo.battlepass.model.PassProgress;
import it.bamboo.battlepass.model.PlayerData;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlayerDataFormatTest {

    @Test
    void roundTrip() throws InvalidConfigurationException {
        UUID id = UUID.randomUUID();
        PlayerData data = new PlayerData(id);
        PassProgress p = data.progress("season-1");
        p.setXp(12_500);
        p.setPremium(true);
        p.markClaimed(3, Lane.FREE);
        p.markClaimed(1, Lane.FREE);
        p.markClaimed(2, Lane.PREMIUM);
        data.progress("untouched"); // blank: not written

        YamlConfiguration y = new YamlConfiguration();
        y.loadFromString(PlayerDataStore.serialize(data));
        assertFalse(y.contains("passes.untouched"));
        assertEquals(List.of(1, 3), y.getIntegerList("passes.season-1.claimed-free"));

        PassProgress back = PlayerDataStore.parse(id, y).progress("season-1");
        assertEquals(12_500, back.xp());
        assertTrue(back.premium());
        assertEquals(Set.of(1, 3), back.claimed(Lane.FREE));
        assertEquals(Set.of(2), back.claimed(Lane.PREMIUM));
    }

    @Test
    void missingFieldsMeanNoProgress() throws InvalidConfigurationException {
        YamlConfiguration y = new YamlConfiguration();
        y.loadFromString("passes:\n  s1:\n    xp: 40\n");
        PassProgress p = PlayerDataStore.parse(UUID.randomUUID(), y).progress("s1");
        assertEquals(40, p.xp());
        assertFalse(p.premium());
        assertTrue(p.claimed(Lane.FREE).isEmpty());
    }
}
