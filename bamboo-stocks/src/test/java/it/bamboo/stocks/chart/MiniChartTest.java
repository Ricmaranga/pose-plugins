package it.bamboo.stocks.chart;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MiniChartTest {

    /** F = full block, H = half block, U/u = rising bright/fill, D/d = falling, e = empty. */
    private static final MiniChart.Style S = new MiniChart.Style("F", "H", "U", "u", "D", "d", "e");

    @Test
    void columnsRiseWithTheirValues() {
        // Two lines = four steps: 1 -> a half block at the bottom, 4 -> two full blocks.
        assertEquals(List.of("eFFUHF", "UHFuFF"), MiniChart.render(List.of(1.0, 2.0, 3.0, 4.0), 2, true, S));
    }

    @Test
    void aFallingChartUsesTheDownColoursAndMissingValuesStayEmpty() {
        assertEquals(List.of("eFDFF"), MiniChart.render(Arrays.asList(Double.NaN, 5.0, 5.0), 1, false, S));
    }

    @Test
    void everyLineHasOneCharacterPerValue() {
        List<Double> values = List.of(3.0, 1.0, 4.0, 1.0, 5.0, 9.0, 2.0, 6.0);
        for (String line : MiniChart.render(values, 4, true, MiniChart.Style.DEFAULT)) {
            assertEquals(values.size(), line.replaceAll("&.", "").length(), line);
        }
    }
}
