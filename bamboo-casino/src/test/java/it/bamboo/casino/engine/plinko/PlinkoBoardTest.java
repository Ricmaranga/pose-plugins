package it.bamboo.casino.engine.plinko;

import org.junit.jupiter.api.Test;

import java.util.SplittableRandom;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlinkoBoardTest {

    @Test
    void pathAlwaysEndsInTheDrawnBinMovingOneColumnAtATime() {
        SplittableRandom rng = new SplittableRandom(3);
        for (int target = 0; target < PlinkoBoard.BINS; target++) {
            for (int i = 0; i < 200; i++) {
                int[] path = PlinkoBoard.path(target, 4, rng);
                assertEquals(target, path[path.length - 1]);
                int prev = PlinkoBoard.START;
                for (int col : path) {
                    assertTrue(Math.abs(col - prev) <= 1);
                    assertTrue(col >= 0 && col < PlinkoBoard.BINS);
                    prev = col;
                }
            }
        }
    }

    @Test
    void dropFollowsTheWeights() {
        PlinkoBoard b = new PlinkoBoard("t", "t", new double[]{1, 1, 1, 1, 1, 1, 1, 1, 1}, new double[]{0, 0, 0, 0, 1, 0, 0, 0, 3});
        SplittableRandom rng = new SplittableRandom(1);
        int edge = 0, n = 40_000;
        for (int i = 0; i < n; i++) {
            int bin = b.drop(rng);
            assertTrue(bin == 4 || bin == 8);
            if (bin == 8) edge++;
        }
        assertEquals(0.75, edge / (double) n, 0.01);
    }

    @Test
    void rejectsWrongSizes() {
        assertThrows(IllegalArgumentException.class, () -> new PlinkoBoard("x", "x", new double[]{1, 2}, new double[]{1, 2}));
    }
}
