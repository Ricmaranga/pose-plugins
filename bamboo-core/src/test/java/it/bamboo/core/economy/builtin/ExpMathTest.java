package it.bamboo.core.economy.builtin;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ExpMathTest {

    @Test
    void knownTotalsFromTheWiki() {
        assertEquals(0, ExpMath.totalForLevel(0));
        assertEquals(352, ExpMath.totalForLevel(16));
        assertEquals(1395, ExpMath.totalForLevel(30));
        assertEquals(1628, ExpMath.totalForLevel(32));
    }

    @Test
    void totalsAndPerLevelCostsAgree() {
        // total(L+1) - total(L) must equal the cost of level L, for every level: catches formula typos.
        for (int l = 0; l < 200; l++) {
            assertEquals(ExpMath.toNextLevel(l), ExpMath.totalForLevel(l + 1) - ExpMath.totalForLevel(l), "level " + l);
        }
    }
}
