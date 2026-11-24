package it.bamboo.stocks.market;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PriceModelTest {

    @Test
    void withoutDriftTheExpectedPriceStaysWhereItIs() {
        Random rng = new Random(7);
        int n = 200_000;
        double sum = 0;
        for (int i = 0; i < n; i++) sum += PriceModel.step(100, 0.05, 0, 1, rng);
        // Standard error of the mean: 100 * 0.05 / sqrt(n) = 0.011.
        assertEquals(100, sum / n, 0.08);
    }

    @Test
    void aDayMovesAboutTheVolatility() {
        Random rng = new Random(11);
        int n = 100_000;
        double sum = 0, sq = 0;
        for (int i = 0; i < n; i++) {
            double r = Math.log(PriceModel.step(100, 0.03, 0, 1, rng) / 100);
            sum += r;
            sq += r * r;
        }
        double mean = sum / n;
        assertEquals(0.03, Math.sqrt(sq / n - mean * mean), 0.001);
    }

    @Test
    void manySmallStepsMoveLikeOneBigOne() {
        // A day of one-minute steps spreads like one one-day step: the tick length doesn't change the market.
        Random rng = new Random(5);
        int days = 2000;
        double sq = 0;
        for (int d = 0; d < days; d++) {
            double p = 100;
            for (int m = 0; m < 1440; m++) p = PriceModel.step(p, 0.04, 0, 1.0 / 1440, rng);
            double r = Math.log(p / 100);
            sq += r * r;
        }
        assertEquals(0.04, Math.sqrt(sq / days), 0.003);
    }

    @Test
    void driftGivesItsYearlyChange() {
        assertEquals(105, PriceModel.step(100, 0, 0.05, 365, new Random(1)), 1e-6);
        assertEquals(100, PriceModel.step(100, 0.5, 0, 0, new Random(1)), 1e-12);
    }

    @Test
    void newsAreAsLikelyUpAsDownAndStayInTheirRange() {
        Random rng = new Random(3);
        int n = 20_000, up = 0;
        double sum = 0;
        for (int i = 0; i < n; i++) {
            double m = PriceModel.newsMove(0.03, 0.10, rng);
            assertTrue(Math.abs(m) >= 0.03 - 1e-12 && Math.abs(m) <= 0.10 + 1e-12, "move " + m);
            if (m > 0) up++;
            sum += m;
        }
        assertEquals(0.5, up / (double) n, 0.02);
        // On average a news doesn't move the price: the market stays unpredictable.
        assertEquals(0, sum / n, 0.003);
    }

    @Test
    void newsChanceFollowsTheRate() {
        assertEquals(1 - Math.exp(-1), PriceModel.newsChance(1, 1), 1e-12);
        assertEquals(0, PriceModel.newsChance(0, 1));
        assertTrue(PriceModel.newsChance(0.5, 20.0 / 86400) < 0.0002);
    }

    @Test
    void pricesStayPositiveAndFinite() {
        assertEquals(PriceModel.MIN_PRICE, PriceModel.clamp(0));
        assertEquals(PriceModel.MIN_PRICE, PriceModel.clamp(Double.NaN));
        assertEquals(PriceModel.MAX_PRICE, PriceModel.clamp(Double.POSITIVE_INFINITY));
        assertEquals(12.5, PriceModel.clamp(12.5));
    }
}
