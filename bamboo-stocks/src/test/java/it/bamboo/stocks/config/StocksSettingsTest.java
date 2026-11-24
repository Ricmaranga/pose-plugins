package it.bamboo.stocks.config;

import it.bamboo.stocks.market.PriceHistory;
import it.bamboo.stocks.market.StockSpec;
import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StocksSettingsTest {

    private static YamlConfiguration resource(String name) throws Exception {
        YamlConfiguration y = new YamlConfiguration();
        try (var in = new InputStreamReader(Objects.requireNonNull(StocksSettingsTest.class.getResourceAsStream(name)), StandardCharsets.UTF_8)) {
            y.load(in);
        }
        return y;
    }

    @Test
    void shippedFilesLoad() throws Exception {
        StocksSettings s = StocksSettings.load(resource("/config.yml"), resource("/stocks.yml"), Logger.getAnonymousLogger());
        assertEquals("vault", s.currency());
        assertEquals(20, s.tickSeconds());
        assertEquals(0.01, s.fee(), 1e-12);
        assertEquals(10, s.stocks().size());
        StockSpec diam = s.stocks().get("DIAM");
        assertEquals(0.025, diam.volatility(), 1e-12);
        assertEquals(0, diam.drift());
        assertTrue(diam.enabled());
        assertEquals(2, s.stocks().get("BOOM").goodNews().size());
        assertFalse(s.news().good().isEmpty());
        assertFalse(s.news().bad().isEmpty());
        for (StockSpec spec : s.stocks().values()) assertNotNull(Material.matchMaterial(spec.icon()), spec.id() + " icon");

        assertEquals(6, s.timeframes().size());
        assertEquals("1 day", s.timeframes().get(s.defaultTimeframe()).name());
        // Every chart length has candles that reach back over its nine columns.
        for (StocksSettings.Timeframe tf : s.timeframes()) {
            long span = 9 * tf.column();
            assertTrue(PriceHistory.LEVELS.get(PriceHistory.pick(tf.column(), span)).span() >= span, tf.name());
        }
    }

    @Test
    void guiAndMessagesLoad() throws Exception {
        assertEquals("█", resource("/gui.yml").getString("mini-chart.full"));
        assertTrue(resource("/messages.yml").getString("news.broadcast-up", "").contains("{headline}"));
    }

    @Test
    void durationsParse() {
        assertEquals(7 * PriceHistory.MINUTE, StocksSettings.parseDuration("7m"));
        assertEquals(36 * PriceHistory.HOUR, StocksSettings.parseDuration("1d 12h"));
        assertEquals(2 * 7 * PriceHistory.DAY, StocksSettings.parseDuration("2w"));
        assertEquals(-1, StocksSettings.parseDuration("7 minutes"));
        assertEquals(-1, StocksSettings.parseDuration("abc"));
        assertEquals(-1, StocksSettings.parseDuration(""));
        assertEquals(-1, StocksSettings.parseDuration("0m"));
    }
}
