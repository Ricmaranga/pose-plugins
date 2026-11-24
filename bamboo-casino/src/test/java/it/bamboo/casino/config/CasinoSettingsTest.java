package it.bamboo.casino.config;

import it.bamboo.casino.Game;
import it.bamboo.casino.engine.plinko.PlinkoBoard;
import it.bamboo.casino.engine.wheel.WheelLayout;
import it.bamboo.core.util.SoundEffect;
import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CasinoSettingsTest {

    private static CasinoSettings shipped() throws Exception {
        YamlConfiguration y = new YamlConfiguration();
        try (var in = new InputStreamReader(Objects.requireNonNull(CasinoSettingsTest.class.getResourceAsStream("/config.yml")), StandardCharsets.UTF_8)) {
            y.load(in);
        }
        return CasinoSettings.load(y, Logger.getAnonymousLogger());
    }

    @Test
    void shippedGuiFileLoadsWithValidWinFlashColours() throws Exception {
        YamlConfiguration g = new YamlConfiguration();
        try (var in = new InputStreamReader(Objects.requireNonNull(CasinoSettingsTest.class.getResourceAsStream("/gui.yml")), StandardCharsets.UTF_8)) {
            g.load(in);
        }
        assertTrue(g.getBoolean("win-flash.enabled"));
        for (String key : List.of("win-flash.colors", "win-flash.big-colors")) {
            List<String> names = g.getStringList(key);
            assertFalse(names.isEmpty(), key);
            for (String n : names) assertNotNull(Material.matchMaterial(n), key + ": " + n);
        }
        assertTrue(g.getBoolean("blackjack-menu.click-to-reveal"));
        assertTrue(g.getBoolean("baccarat-menu.click-to-reveal"));
    }

    @Test
    void shippedWheelFillsEveryCellAndKeepsAHouseEdge() throws Exception {
        WheelLayout w = shipped().wheel();
        assertEquals(CasinoSettings.WHEEL_CELLS, w.size());
        assertEquals(14, w.count("lose"));
        assertTrue(w.rtp() > 0.9 && w.rtp() < 0.99, "wheel RTP " + w.rtp());
    }

    @Test
    void shippedPlinkoBoardsKeepAHouseEdge() throws Exception {
        var boards = shipped().plinko();
        assertEquals(3, boards.size());
        for (PlinkoBoard b : boards.values()) assertTrue(b.rtp() > 0.9 && b.rtp() < 0.99, b.id() + " RTP " + b.rtp());
    }

    @Test
    void shippedLiveTablesCrashCurveAndShoe() throws Exception {
        CasinoSettings s = shipped();
        assertEquals(0.05, s.crash().speed());
        assertEquals(0.005, s.crash().acceleration());
        // Live tables are opt-in: both games start solo.
        assertFalse(s.live(Game.WHEEL).enabled());
        assertFalse(s.live(Game.CRASH).enabled());
        assertEquals(20, s.live(Game.WHEEL).bettingSeconds());
        assertEquals(10, s.live(Game.CRASH).bettingSeconds());
        assertFalse(s.live(Game.BLACKJACK).enabled()); // no live table at all
        assertEquals(0.75, s.shoe().cutCard());
        assertTrue(s.shoe().reshuffleOnRaise());
    }

    @Test
    void liveSettingsAreKeptInRange() throws Exception {
        YamlConfiguration y = new YamlConfiguration();
        y.loadFromString("""
                games:
                  wheel: {live: {enabled: true, betting-seconds: 1, result-seconds: 999, event-seconds: 99999}}
                  crash: {speed: 5, acceleration: -1}
                  blackjack: {cut-card: 2}
                """);
        CasinoSettings s = CasinoSettings.load(y, Logger.getAnonymousLogger());
        CasinoSettings.Live w = s.live(Game.WHEEL);
        assertTrue(w.enabled());
        assertEquals(5, w.bettingSeconds());
        assertEquals(60, w.resultSeconds());
        assertEquals(600, w.eventSeconds());
        assertEquals(1, s.crash().speed());
        assertEquals(0, s.crash().acceleration());
        assertEquals(0.95, s.shoe().cutCard());
    }

    @Test
    void gameSectionsOverrideTheDefaults() throws Exception {
        YamlConfiguration y = new YamlConfiguration();
        y.loadFromString("""
                defaults: {currency: vault, min-bet: 5, max-bet: 500, chips: [5, 50]}
                games:
                  crash: {currency: playerpoints, max-bet: 50}
                """);
        CasinoSettings s = CasinoSettings.load(y, Logger.getAnonymousLogger());
        GameSettings crash = s.game(Game.CRASH);
        assertEquals("playerpoints", crash.currency());
        assertEquals(5, crash.minBet());
        assertEquals(50, crash.maxBet());
        assertEquals(2, crash.chips().size());
        assertEquals("vault", s.game(Game.ROULETTE).currency());
        assertEquals(500, s.game(Game.ROULETTE).clamp(10_000));
    }

    @Test
    void soundsParseKeyVolumeAndPitch() {
        SoundEffect e = SoundEffect.parse("block.note_block.hat 0.5 1.8");
        assertEquals("block.note_block.hat", e.key());
        assertEquals(0.5f, e.volume());
        assertEquals(1.8f, e.pitch());
        assertEquals("", SoundEffect.parse("").key());
    }
}
