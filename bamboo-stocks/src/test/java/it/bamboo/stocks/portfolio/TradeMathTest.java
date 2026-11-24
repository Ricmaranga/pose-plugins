package it.bamboo.stocks.portfolio;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TradeMathTest {

    @Test
    void aBuyRoundsUpAndASaleRoundsDown() {
        TradeMath.Quote buy = TradeMath.buy(10.005, 3, 0.01, false);
        assertEquals(30.015, buy.value(), 1e-9);
        assertEquals(0.30015, buy.fee(), 1e-9);
        assertEquals(30.32, buy.total(), 1e-9);
        assertEquals(29.71, TradeMath.sell(10.005, 3, 0.01, false).total(), 1e-9);
    }

    @Test
    void wholeNumberCurrenciesRoundToWholeUnits() {
        assertEquals(4, TradeMath.buy(1.5, 2, 0.01, true).total());
        assertEquals(2, TradeMath.sell(1.5, 2, 0.01, true).total());
    }

    @Test
    void buyingAndSellingAtOnceNeverMakesMoney() {
        for (double price : new double[]{0.0001, 0.37, 1, 12.345, 999.99}) {
            for (long n : new long[]{1, 7, 1000}) {
                for (boolean whole : new boolean[]{false, true}) {
                    double paid = TradeMath.buy(price, n, 0, whole).total(), got = TradeMath.sell(price, n, 0, whole).total();
                    assertTrue(got <= paid + 1e-9, price + " x " + n + (whole ? " whole" : ""));
                }
            }
        }
    }

    @Test
    void affordableSharesFitTheMoneyAndTheCap() {
        long n = TradeMath.affordable(10, 0.01, false, 1000, 1_000_000);
        assertEquals(99, n);
        assertTrue(TradeMath.buy(10, n, 0.01, false).total() <= 1000);
        assertEquals(5, TradeMath.affordable(10, 0.01, false, 1000, 5));
        assertEquals(0, TradeMath.affordable(10, 0.01, false, 5, 100));
        assertEquals(0, TradeMath.affordable(0, 0.01, false, 5, 100));
    }
}
