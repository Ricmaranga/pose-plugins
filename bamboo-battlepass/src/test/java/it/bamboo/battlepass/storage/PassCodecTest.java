package it.bamboo.battlepass.storage;

import it.bamboo.battlepass.model.Lane;
import it.bamboo.battlepass.model.Pass;
import it.bamboo.battlepass.model.Reward;
import it.bamboo.battlepass.model.XpCurve;
import it.bamboo.battlepass.util.Dates;
import it.bamboo.core.economy.Cost;
import it.bamboo.core.economy.Price;
import org.bukkit.Material;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.time.ZoneId;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PassCodecTest {

    private static final ZoneId ROME = ZoneId.of("Europe/Rome");

    @Test
    void roundTripKeepsEverySetting() {
        Pass p = new Pass("season-2");
        p.setName("&6Season 2");
        p.setEnabled(false);
        p.setStart(Dates.parse("2026-12-01", ROME));
        p.setEnd(Dates.parse("2027-02-01 18:30", ROME));
        p.setLevels(50);
        p.setCurve(new XpCurve(800, 25));
        p.setPremiumPermission("ranks.vip");
        p.setPremiumPrice(Price.of(new Cost("vault", 50000)));
        Reward r = p.rewardOrCreate(7, Lane.PREMIUM);
        r.setName("&dCrate");
        r.addCommand("/crate give {player} rare 1");
        r.setCurrencies(Price.of(new Cost("exp_levels", 5)));

        YamlConfiguration y = new YamlConfiguration();
        PassCodec.write(y, List.of(p), ROME);
        Pass back = PassCodec.read(y, ROME, null).get("season-2");

        assertEquals("&6Season 2", back.name());
        assertFalse(back.enabled());
        assertEquals(p.start(), back.start());
        assertEquals(p.end(), back.end());
        assertEquals(50, back.levels());
        assertEquals(new XpCurve(800, 25), back.curve());
        assertEquals("ranks.vip", back.premiumPermission());
        assertEquals(p.premiumPrice(), back.premiumPrice());
        Reward rb = back.reward(7, Lane.PREMIUM);
        assertEquals("&dCrate", rb.name());
        assertEquals(List.of("crate give {player} rare 1"), rb.commands()); // leading slash dropped
        assertEquals(r.currencies(), rb.currencies());
        assertNull(back.reward(7, Lane.FREE));
    }

    @Test
    void defaultPremiumPermissionIsNotWrittenAsCustom() {
        Pass p = new Pass("s1");
        YamlConfiguration y = new YamlConfiguration();
        PassCodec.write(y, List.of(p), ROME);
        assertEquals("", y.getString("passes.s1.premium.permission"));
        assertEquals("bbbattlepass.premium.s1", PassCodec.read(y, ROME, null).get("s1").premiumPermission());
    }

    @Test
    void readsAHandWrittenFile() throws InvalidConfigurationException {
        YamlConfiguration y = new YamlConfiguration();
        y.loadFromString("""
                passes:
                  s1:
                    name: "&6Season 1"
                    levels: 10
                    rewards:
                      '1':
                        free:
                          commands: ["say hi {player}"]
                        premium:
                          name: "&dCrate"
                          currencies: {vault: 1000}
                      'abc':
                        free:
                          commands: ["say skipped"]
                  "Bad Id!":
                    levels: 5
                """);
        Map<String, Pass> passes = PassCodec.read(y, ROME, null);
        assertEquals(1, passes.size());
        Pass p = passes.get("s1");
        assertTrue(p.enabled()); // default
        assertEquals(new XpCurve(1000, 0), p.curve());

        assertEquals(List.of("say hi {player}"), p.reward(1, Lane.FREE).commands());
        Reward premium = p.reward(1, Lane.PREMIUM);
        assertEquals("&dCrate", premium.name());
        assertEquals(Price.of(new Cost("vault", 1000)), premium.currencies());
        assertEquals(1, p.rewards(Lane.FREE).size()); // 'abc' is not a level
    }

    @Test
    void blankRewardsAreLeftOutOfTheFile() {
        Pass p = new Pass("s1");
        p.rewardOrCreate(3, Lane.FREE); // created by the editor, then nothing set
        YamlConfiguration y = new YamlConfiguration();
        PassCodec.write(y, List.of(p), ROME);
        assertFalse(y.contains("passes.s1.rewards"));
    }

    // Items themselves need a running server (Material.isItem, ItemStack); the shorthand parsing does not.
    @Test
    void itemShorthand() {
        assertEquals(new PassCodec.ItemSpec(Material.DIAMOND, 16), PassCodec.parseSpec("DIAMOND 16"));
        assertEquals(new PassCodec.ItemSpec(Material.BREAD, 1), PassCodec.parseSpec("bread"));
        assertNull(PassCodec.parseSpec("NOT_A_THING 3"));
        assertNull(PassCodec.parseSpec("diamond five"));
        assertNull(PassCodec.parseSpec("diamond 0"));
        assertNull(PassCodec.parseSpec("diamond 5 extra"));
        assertNull(PassCodec.parseSpec(" "));
    }
}
