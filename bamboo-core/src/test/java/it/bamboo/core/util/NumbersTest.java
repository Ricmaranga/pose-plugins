package it.bamboo.core.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class NumbersTest {

    @Test
    void formatUsesGroupingAndAtMostTwoDecimals() {
        assertEquals("1,234,567.5", Numbers.format(1234567.5));
        assertEquals("5,000", Numbers.format(5000));
        assertEquals("0.13", Numbers.format(0.125));
    }

    @Test
    void compactUsesSuffixes() {
        assertEquals("999", Numbers.compact(999));
        assertEquals("1.5k", Numbers.compact(1500));
        assertEquals("2.35M", Numbers.compact(2_345_678));
        assertEquals("-3B", Numbers.compact(-3_000_000_000d));
    }

    @Test
    void parseDoubleAcceptsSuffixesAndSeparators() {
        assertEquals(1500.0, Numbers.parseDouble("1.5k"));
        assertEquals(2_000_000.0, Numbers.parseDouble("2M"));
        assertEquals(1500.0, Numbers.parseDouble("1,500"));
        assertNull(Numbers.parseDouble("abc"));
        assertNull(Numbers.parseDouble(""));
        assertNull(Numbers.parseDouble("NaN"));
        assertNull(Numbers.parseDouble(null));
    }

    @Test
    void saturatedMathNeverWraps() {
        assertEquals(Long.MAX_VALUE, Numbers.saturatedAdd(Long.MAX_VALUE, 1));
        assertEquals(Long.MIN_VALUE, Numbers.saturatedAdd(Long.MIN_VALUE, -1));
        assertEquals(Long.MAX_VALUE, Numbers.saturatedMultiply(Long.MAX_VALUE / 2, 3));
        assertEquals(Long.MIN_VALUE, Numbers.saturatedMultiply(Long.MAX_VALUE / 2, -3));
        assertEquals(42, Numbers.saturatedMultiply(6, 7));
    }
}
