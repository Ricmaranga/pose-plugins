package it.bamboo.casino.engine.roulette;

import it.bamboo.casino.engine.roulette.BetBoard.Spot;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RouletteTest {

    @Test
    void wheelsContainEveryPocketOnce() {
        int[] eu = Roulette.EUROPEAN.order();
        Arrays.sort(eu);
        for (int i = 0; i <= 36; i++) assertEquals(i, eu[i]);
        int[] us = Roulette.AMERICAN.order();
        Arrays.sort(us);
        for (int i = 0; i <= 37; i++) assertEquals(i, us[i]);
    }

    @Test
    void colorsAlternateAroundTheWheelLikeARealOne() {
        for (Roulette wheel : Roulette.values()) {
            for (int i = 0; i < wheel.size(); i++) {
                int a = wheel.pocketAt(i), b = wheel.pocketAt(i + 1);
                if (Roulette.isZero(a) || Roulette.isZero(b)) continue;
                assertTrue(Roulette.color(a) != Roulette.color(b), wheel + ": " + a + " and " + b + " are next to each other");
            }
        }
    }

    @Test
    void outsideBetsLoseOnZero() {
        for (BetType t : BetType.values()) {
            if (t == BetType.STRAIGHT) continue;
            assertFalse(t.wins(0, -1), t.name());
            assertFalse(t.wins(Roulette.DOUBLE_ZERO, -1), t.name());
        }
        assertTrue(BetType.STRAIGHT.wins(0, 0));
        assertTrue(BetType.STRAIGHT.wins(Roulette.DOUBLE_ZERO, Roulette.DOUBLE_ZERO));
    }

    @Test
    void columnsAndDozens() {
        assertTrue(BetType.COLUMN_1.wins(34, -1));
        assertTrue(BetType.COLUMN_2.wins(35, -1));
        assertTrue(BetType.COLUMN_3.wins(36, -1));
        assertTrue(BetType.DOZEN_2.wins(13, -1));
        assertFalse(BetType.DOZEN_2.wins(25, -1));
    }

    @Test
    void everyBetReturnsTheWheelsRtp() {
        for (Roulette wheel : Roulette.values()) {
            for (BetType t : BetType.values()) {
                double paid = 0;
                for (int i = 0; i < wheel.size(); i++) {
                    BetBoard b = new BetBoard();
                    b.add(t == BetType.STRAIGHT ? Spot.straight(17) : Spot.of(t), 1);
                    paid += b.returnFor(wheel.pocketAt(i));
                }
                assertEquals(wheel.rtp(), paid / wheel.size(), 1e-9, wheel + " " + t);
            }
        }
    }

    @Test
    void boardAddsAndRemovesChips() {
        BetBoard b = new BetBoard();
        b.add(Spot.of(BetType.RED), 100);
        b.add(Spot.of(BetType.RED), 50);
        b.add(Spot.straight(7), 10);
        assertEquals(160, b.total());
        b.remove(Spot.of(BetType.RED), 200);
        assertEquals(10, b.total());
        assertEquals(360, b.returnFor(7));
        assertEquals(0, b.returnFor(8));
    }
}
