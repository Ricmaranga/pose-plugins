package it.bamboo.stocks.market;

import org.junit.jupiter.api.Test;

import java.util.List;

import static it.bamboo.stocks.market.PriceHistory.DAY;
import static it.bamboo.stocks.market.PriceHistory.HOUR;
import static it.bamboo.stocks.market.PriceHistory.MINUTE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PriceHistoryTest {

    /** Midnight UTC, so every resolution starts a candle there. */
    private static final long T0 = 1_700_000_000_000L - Math.floorMod(1_700_000_000_000L, DAY);

    @Test
    void everyPriceUpdatesTheCandleOfEachResolution() {
        PriceHistory h = new PriceHistory();
        h.record(T0, 100);
        h.record(T0 + 20_000, 104);
        h.record(T0 + 40_000, 98);
        h.record(T0 + MINUTE, 101);
        List<List<Candle>> snap = h.snapshot();
        assertEquals(List.of(new Candle(T0, 100, 104, 98, 98), new Candle(T0 + MINUTE, 98, 101, 98, 101)), snap.get(0));
        // A new candle opens where the last one closed.
        assertEquals(List.of(new Candle(T0, 100, 104, 98, 101)), snap.get(1));
        assertEquals(List.of(new Candle(T0, 100, 104, 98, 101)), snap.get(2));
        assertEquals(101, h.last());
    }

    @Test
    void columnsMergeCandlesAndLeaveEmptyPeriodsEmpty() {
        PriceHistory h = new PriceHistory();
        for (int m = 0; m < 10; m++) h.record(T0 + m * MINUTE, 100 + m);
        h.record(T0 + 15 * MINUTE, 120); // nothing in minutes 10 to 14
        long now = T0 + 19 * MINUTE + 30_000;

        PriceHistory.View v = h.view(now, 5 * MINUTE, 4, 0);
        assertEquals(T0, v.firstStart());
        assertEquals(new Candle(T0, 100, 104, 100, 104), v.columns().get(0));
        assertEquals(new Candle(T0 + 5 * MINUTE, 104, 109, 104, 109), v.columns().get(1));
        assertNull(v.columns().get(2));
        assertEquals(new Candle(T0 + 15 * MINUTE, 109, 120, 109, 120), v.columns().get(3));
        assertTrue(Double.isNaN(v.before()));

        assertEquals(109, h.view(now, 5 * MINUTE, 1, 0).before());
        // Two columns back in time.
        PriceHistory.View back = h.view(now, 5 * MINUTE, 2, 2);
        assertEquals(T0, back.firstStart());
        assertEquals(v.columns().subList(0, 2), back.columns());
    }

    @Test
    void longColumnsComeFromCoarserResolutions() {
        assertEquals(0, PriceHistory.pick(7 * MINUTE, 63 * MINUTE));
        // 160 minutes is not whole hours, and the minute candles cover the whole day.
        assertEquals(0, PriceHistory.pick(160 * MINUTE, 9 * 160 * MINUTE));
        assertEquals(1, PriceHistory.pick(19 * HOUR, 9 * 19 * HOUR));
        assertEquals(2, PriceHistory.pick(41 * DAY, 9 * 41 * DAY));
    }

    @Test
    void priceAtFindsThePriceOfThatMoment() {
        PriceHistory h = new PriceHistory();
        h.record(T0, 50);
        h.record(T0 + 2 * MINUTE, 60);
        assertEquals(50, h.priceAt(T0 + MINUTE));
        assertEquals(60, h.priceAt(T0 + 3 * MINUTE));
        assertEquals(50, h.priceAt(T0 - DAY), "before the history: its first price");
        assertTrue(Double.isNaN(new PriceHistory().priceAt(T0)));
    }

    @Test
    void oldCandlesAreDropped() {
        PriceHistory h = new PriceHistory();
        int capacity = PriceHistory.LEVELS.get(0).capacity();
        for (int m = 0; m < capacity + 10; m++) h.record(T0 + m * MINUTE, 100);
        List<Candle> minutes = h.snapshot().get(0);
        assertEquals(capacity, minutes.size());
        assertEquals(T0 + 10 * MINUTE, minutes.get(0).start());
    }

    @Test
    void savedTextReadsBack() {
        PriceHistory h = new PriceHistory();
        for (int m = 0; m < 200; m++) h.record(T0 + m * MINUTE, 100 + Math.sin(m) * 5);
        PriceHistory back = PriceHistory.parse(PriceHistory.format(h.snapshot(), "test"));
        List<List<Candle>> a = h.snapshot(), b = back.snapshot();
        for (int level = 0; level < a.size(); level++) {
            assertEquals(a.get(level).size(), b.get(level).size());
            for (int i = 0; i < a.get(level).size(); i++) {
                assertEquals(a.get(level).get(i).start(), b.get(level).get(i).start());
                assertEquals(a.get(level).get(i).close(), b.get(level).get(i).close(), 1e-3);
            }
        }
        // A damaged line is skipped, the rest is kept.
        PriceHistory broken = PriceHistory.parse("level,60000\n123,abc\n" + T0 + ",1,2,0.5,1.5\n");
        assertEquals(1, broken.snapshot().get(0).size());
        assertEquals(1.5, broken.last());
    }
}
