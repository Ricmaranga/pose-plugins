package it.bamboo.stocks.chart;

import it.bamboo.stocks.market.Candle;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BlockChartTest {

    private static Candle c(double close) {
        return new Candle(0, close, close, close, close);
    }

    @Test
    void columnsReachFromTheLowestToTheHighestRow() {
        BlockChart.Layout l = BlockChart.layout(List.of(c(100), c(110), c(120), c(130), c(140)), Double.NaN, 5);
        assertEquals(List.of(1, 2, 3, 4, 5), l.columns().stream().map(BlockChart.Column::level).toList());
        assertEquals(BlockChart.Cell.LINE, l.cell(4, 0));
        assertEquals(BlockChart.Cell.AREA, l.cell(4, 4));
        assertEquals(BlockChart.Cell.LINE, l.cell(0, 4));
        assertEquals(BlockChart.Cell.SKY, l.cell(0, 3));
        assertEquals(140, l.rowPrice(0), 1e-9);
        assertEquals(100, l.rowPrice(4), 1e-9);
        assertTrue(l.up());
        assertEquals(0.4, l.change(), 1e-9);
    }

    @Test
    void periodsWithoutPricesCarryTheLastOne() {
        List<Candle> p = Arrays.asList(null, c(100), null, c(120));
        BlockChart.Layout l = BlockChart.layout(p, Double.NaN, 5);
        assertEquals(0, l.columns().get(0).level(), "before any price: an empty column");
        assertFalse(l.columns().get(0).carried());
        assertTrue(l.columns().get(2).carried());
        assertEquals(100, l.columns().get(2).close());
        assertEquals(l.columns().get(1).level(), l.columns().get(2).level());

        BlockChart.Layout withBefore = BlockChart.layout(p, 90, 5);
        assertTrue(withBefore.columns().get(0).carried());
        assertEquals(90, withBefore.columns().get(0).close());
        assertEquals(90, withBefore.first());
    }

    @Test
    void calmPricesStayFlatInsteadOfFillingTheChart() {
        BlockChart.Layout l = BlockChart.layout(List.of(c(100), c(100.01), c(100.02)), Double.NaN, 5);
        for (BlockChart.Column col : l.columns()) assertEquals(3, col.level());
    }

    @Test
    void aFallingViewIsDownAndEachColumnKnowsItsChange() {
        BlockChart.Layout l = BlockChart.layout(List.of(c(100), c(90)), 100, 5);
        assertFalse(l.up());
        assertEquals(-0.1, l.change(), 1e-9);
        assertEquals(0, l.columns().get(0).change(), 1e-9);
        assertEquals(-0.1, l.columns().get(1).change(), 1e-9);
    }

    @Test
    void anEmptyViewFillsNothing() {
        BlockChart.Layout l = BlockChart.layout(Arrays.asList(null, null), Double.NaN, 5);
        assertTrue(l.isEmpty());
        assertEquals(0, l.columns().get(1).level());
    }
}
