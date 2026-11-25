package it.bamboo.polls;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TimeTextTest {

    @Test
    void lengthsParse() {
        assertEquals(86_400_000L, TimeText.parse("1d"));
        assertEquals(30 * 3_600_000L, TimeText.parse("1d 6h"));
        assertEquals(90_000L, TimeText.parse("1m30s"));
        assertEquals(0, TimeText.parse("none"));
        assertEquals(0, TimeText.parse("never"));
        assertEquals(-1, TimeText.parse("tomorrow"));
        assertEquals(-1, TimeText.parse("5 minutes"));
        assertEquals(-1, TimeText.parse(""));
    }

    @Test
    void lengthsShowTheirTwoLargestUnits() {
        assertEquals("2d 5h", TimeText.format(2 * 86_400_000L + 5 * 3_600_000L + 59_000));
        assertEquals("3h 12m", TimeText.format(3 * 3_600_000L + 12 * 60_000L));
        assertEquals("4m 10s", TimeText.format(250_000));
        assertEquals("45m", TimeText.format(45 * 60_000L + 5000));
        assertEquals("0s", TimeText.format(-5));
    }
}
