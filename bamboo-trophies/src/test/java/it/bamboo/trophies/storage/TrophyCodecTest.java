package it.bamboo.trophies.storage;

import it.bamboo.trophies.model.Trophy;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TrophyCodecTest {

    @Test
    void roundTripKeepsEveryField() {
        Trophy t = new Trophy("abc", "&6Gold Cup", 7, Material.DIAMOND_BLOCK, List.of("&7line 1", "&7line 2"),
                "dGV4dHVyZQ==", Color.fromRGB(10, 20, 30), Trophy.PlacementMode.ALWAYS_PLACEABLE, Material.IRON_BARS);
        YamlConfiguration y = new YamlConfiguration();
        TrophyCodec.write(y, List.of(t));

        Trophy back = TrophyCodec.read(y).get("abc");
        assertEquals("&6Gold Cup", back.name());
        assertEquals(7, back.slot());
        assertEquals(Material.DIAMOND_BLOCK, back.material());
        assertEquals(List.of("&7line 1", "&7line 2"), back.lore());
        assertEquals("dGV4dHVyZQ==", back.customHeadTexture());
        assertEquals(Color.fromRGB(10, 20, 30), back.particleColor());
        assertEquals(Trophy.PlacementMode.ALWAYS_PLACEABLE, back.placementMode());
        assertEquals(Material.IRON_BARS, back.lockedMaterial());
    }

    @Test
    void readsATrophies2FileWithMissingFieldsUsingTheOldDefaults() throws InvalidConfigurationException {
        YamlConfiguration y = new YamlConfiguration();
        y.loadFromString("""
                trophies:
                  first:
                    name: '&eFirst'
                    slot: 2
                    material: emerald_block
                  second:
                    material: NOT_A_BLOCK
                    placement-mode: nonsense
                    particle-color: {r: 999, g: -5, b: 40}
                """);
        Map<String, Trophy> trophies = TrophyCodec.read(y);

        Trophy first = trophies.get("first");
        assertEquals(Material.EMERALD_BLOCK, first.material());
        assertEquals(Trophy.PlacementMode.UNLOCK_REQUIRED, first.placementMode());
        assertEquals(Color.fromRGB(255, 215, 0), first.particleColor());
        assertNull(first.lockedMaterial());
        assertTrue(first.lore().isEmpty());

        Trophy second = trophies.get("second");
        assertEquals(Material.GOLD_BLOCK, second.material());
        assertEquals(Trophy.PlacementMode.UNLOCK_REQUIRED, second.placementMode());
        assertEquals(Color.fromRGB(255, 0, 40), second.particleColor());
    }

    @Test
    void writeReplacesDeletedTrophies() {
        YamlConfiguration y = new YamlConfiguration();
        TrophyCodec.write(y, List.of(Trophy.createDefault("a"), Trophy.createDefault("b")));
        TrophyCodec.write(y, List.of(Trophy.createDefault("b")));
        assertEquals(List.of("b"), List.copyOf(TrophyCodec.read(y).keySet()));
    }
}
