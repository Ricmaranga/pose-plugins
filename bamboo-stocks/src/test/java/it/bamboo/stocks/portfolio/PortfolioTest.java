package it.bamboo.stocks.portfolio;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PortfolioTest {

    @Test
    void aSaleTakesItsPartOfTheCostAtTheAveragePrice() {
        Portfolio p = new Portfolio(UUID.randomUUID());
        p.bought("DIAM", 10, 1010, 10);
        p.bought("DIAM", 10, 1210, 10);
        assertEquals(20, p.shares("DIAM"));
        assertEquals(111, p.holding("DIAM").averageCost(), 1e-9);
        assertEquals(555, p.sold("DIAM", 5, 700, 7), 1e-9);
        assertEquals(15, p.shares("DIAM"));
        assertEquals(1665, p.holding("DIAM").cost(), 1e-9);
        assertEquals(145, p.realized(), 1e-9);
        assertEquals(27, p.fees(), 1e-9);
        assertEquals(3, p.trades());
    }

    @Test
    void sellingEverythingClosesTheHoldingAndUndoPutsItBack() {
        Portfolio p = new Portfolio(UUID.randomUUID());
        p.bought("FLY", 3, 300, 3);
        double basis = p.sold("FLY", 3, 270, 2.7);
        assertNull(p.holding("FLY"));
        assertEquals(-30, p.realized(), 1e-9);
        p.undoSale("FLY", 3, basis, 270, 2.7);
        assertEquals(3, p.shares("FLY"));
        assertEquals(300, p.holding("FLY").cost(), 1e-9);
        assertEquals(0, p.realized(), 1e-9);
        assertEquals(3, p.fees(), 1e-9);
        assertEquals(1, p.trades());
    }

    @Test
    void youCantSellMoreThanYouOwn() {
        Portfolio p = new Portfolio(UUID.randomUUID());
        p.bought("X", 1, 10, 0);
        assertThrows(IllegalArgumentException.class, () -> p.sold("X", 2, 20, 0));
        assertThrows(IllegalArgumentException.class, () -> p.sold("Y", 1, 20, 0));
    }
}
