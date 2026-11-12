package it.bamboo.spawners.storage;

import org.bukkit.Material;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MaterialCodecTest {

    @Test
    void discardedDropsRoundTripSorted() {
        Set<Material> set = EnumSet.of(Material.WHITE_WOOL, Material.MUTTON);
        String text = SpawnerRepository.encodeMaterials(set);
        assertEquals("MUTTON,WHITE_WOOL", text);
        assertEquals(set, SpawnerRepository.decodeMaterials(text));
    }

    @Test
    void emptyAndUnknownValues() {
        assertNull(SpawnerRepository.encodeMaterials(Set.of()));
        assertTrue(SpawnerRepository.decodeMaterials(null).isEmpty());
        assertTrue(SpawnerRepository.decodeMaterials("  ").isEmpty());
        // a material removed by a Minecraft update is dropped, the rest is kept
        assertEquals(EnumSet.of(Material.BONE), SpawnerRepository.decodeMaterials("NOT_A_MATERIAL, bone"));
    }
}
