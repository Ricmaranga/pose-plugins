package it.bamboo.casino.config;

import it.bamboo.casino.Game;
import it.bamboo.casino.engine.plinko.PlinkoBoard;
import it.bamboo.casino.engine.wheel.WheelLayout;
import it.bamboo.core.util.SoundEffect;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
