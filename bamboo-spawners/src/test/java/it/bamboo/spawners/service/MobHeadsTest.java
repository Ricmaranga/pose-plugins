package it.bamboo.spawners.service;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MobHeadsTest {

    /** Mojang rate-limits name lookups, so every player name shipped in gui.yml must be built in. */
    @Test
    void everyDefaultPlayerNameHeadIsBuiltIn() throws Exception {
        YamlConfiguration gui;
        try (InputStream in = MobHeadsTest.class.getClassLoader().getResourceAsStream("gui.yml")) {
            assertNotNull(in);
            gui = YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8));
        }
        ConfigurationSection heads = gui.getConfigurationSection("mob-heads");
        assertNotNull(heads);
        int names = 0;
        for (String mob : heads.getKeys(false)) {
            String value = heads.getString(mob, "");
            if (!value.startsWith("MHF_")) continue;
            names++;
            String url = MobHeads.builtIn(value);
            assertNotNull(url, value + " has no built-in skin");
            assertTrue(url.startsWith("http://textures.minecraft.net/texture/"), url);
        }
        assertTrue(names >= 17);
    }
}
