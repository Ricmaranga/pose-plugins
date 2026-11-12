package it.bamboo.trophies.storage;

import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LegacyImportTest {

    private static YamlConfiguration yaml(String text) throws InvalidConfigurationException {
        YamlConfiguration y = new YamlConfiguration();
        y.loadFromString(text);
        return y;
    }

    @Test
    void copiesShowcaseAndParticleSettingsAndReplacesSlotColours() throws InvalidConfigurationException {
        YamlConfiguration old = yaml("""
                trophy: "Trofeo"
                showcase:
                  title: "&aMy Trophies"
                  rows: 5
                  empty-slot:
                    slots:
                      '3': BLUE_STAINED_GLASS_PANE
                particles:
                  enabled: false
                messages:
                  trophy-locked: "&cNope"
                """);
        YamlConfiguration current = yaml("""
                showcase:
                  title: "default"
                  rows: 3
                  empty-slot:
                    slots:
                      '0': RED_STAINED_GLASS_PANE
                      '3': LIME_STAINED_GLASS_PANE
                particles:
                  enabled: true
                """);

        int copied = LegacyImport.copySettings(old, current);

        assertEquals(4, copied);
        assertEquals("&aMy Trophies", current.getString("showcase.title"));
        assertEquals(5, current.getInt("showcase.rows"));
        assertFalse(current.getBoolean("particles.enabled"));
        assertEquals("BLUE_STAINED_GLASS_PANE", current.getString("showcase.empty-slot.slots.3"));
        assertNull(current.getString("showcase.empty-slot.slots.0"), "slots the admin had removed must stay removed");
        assertFalse(current.contains("trophy"), "the unused 'trophy' word is not imported");
        assertFalse(current.contains("messages"), "messages go to messages.yml, not config.yml");
    }

    @Test
    void copiesOnlyCustomisedMessagesUnderTheirNewKeys() throws InvalidConfigurationException {
        YamlConfiguration old = yaml("""
                messages:
                  trophy-locked: "&cStill locked, mate."
                  trophy-placed: "&a✦ You placed the trophy &e{name}&a in your showcase!"
                  no-permission: "&4Denied."
                """);
        YamlConfiguration messages = yaml("""
                trophy:
                  placed: "{prefix}new default"
                """);

        int copied = LegacyImport.copyMessages(old, messages);

        assertEquals(2, copied);
        assertEquals("&cStill locked, mate.", messages.getString("trophy.locked"));
        assertEquals("&4Denied.", messages.getString("command.no-permission"));
        assertEquals("{prefix}new default", messages.getString("trophy.placed"), "an untouched old default is skipped");
    }

    @Test
    void everyOldMessageHasANewKeyAndADefault() {
        assertEquals(LegacyImport.MESSAGE_KEYS.keySet(), LegacyImport.OLD_DEFAULTS.keySet());
        assertTrue(LegacyImport.MESSAGE_KEYS.size() >= 11);
    }
}
