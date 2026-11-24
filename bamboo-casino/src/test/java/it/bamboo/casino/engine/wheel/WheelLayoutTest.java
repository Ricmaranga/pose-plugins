package it.bamboo.casino.engine.wheel;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WheelLayoutTest {

    private static WheelLayout wheel() {
        return new WheelLayout(List.of(new WheelLayout.Segment("lose", 0, "GRAY_CONCRETE", "Lose"),
                new WheelLayout.Segment("x2", 2, "LIME_CONCRETE", "2x")), 26);
    }

    @Test
    void theLightStopsOnTheTargetAfterAtLeastOneTurn() {
        WheelLayout w = wheel();
        for (int from = 0; from < 26; from++) {
            for (int target = 0; target < 26; target++) {
                int[] delays = w.spinDelays(from, target);
                assertTrue(delays.length >= 26);
                assertEquals(target, (from + delays.length) % 26, "from " + from + " to " + target);
            }
        }
    }

    @Test
    void theLightOnlySlowsDown() {
        int[] delays = wheel().spinDelays(3, 17);
        assertEquals(1, delays[0]);
        for (int i = 1; i < delays.length; i++) assertTrue(delays[i] >= delays[i - 1]);
        assertTrue(delays[delays.length - 1] >= 7);
    }
}
