package it.bamboo.stocks.chart;

import it.bamboo.stocks.market.Candle;

import java.util.ArrayList;
import java.util.List;

/**
 * Lays prices out as a block chart: one column per period, filled from the bottom up to the period's closing price,
 * on a scale from the lowest to the highest close shown. The top filled cell is the line, the cells below it the
 * area. Pure: the menu turns cells into items.
 */
public final class BlockChart {

    /** Smallest range the scale covers, as a share of the price: a calm period stays flat instead of filling the chart. */
    public static final double MIN_RANGE = 0.005;

    public enum Cell {SKY, AREA, LINE}

    /**
     * One column.
     *
     * @param candle  its period's prices, null when nothing traded in it
     * @param close   the price shown (carried from before over a period without prices; NaN before any price)
     * @param change  change from the previous column, as a share
     * @param level   cells filled from the bottom, 0 = an empty column
     * @param carried true when the price comes from an earlier period (the market was not running)
     */
    public record Column(Candle candle, double close, double change, int level, boolean carried) {
    }

    /**
     * @param first the price the view is compared with: the last one before it, or its first open
     * @param last  the last price shown
     */
    public record Layout(List<Column> columns, int rows, double min, double max, double first, double last) {

        /** The cell at {@code column}, {@code row} (row 0 = top). */
        public Cell cell(int column, int row) {
            int level = columns.get(column).level();
            int fromBottom = rows - row;
            if (fromBottom > level) return Cell.SKY;
            return fromBottom == level ? Cell.LINE : Cell.AREA;
        }

        /** The price a row stands for (row 0 = top). */
        public double rowPrice(int row) {
            if (rows <= 1) return (min + max) / 2;
            return min + (max - min) * (rows - 1 - row) / (rows - 1);
        }

        /** Change over the whole view, as a share. */
        public double change() {
            return first > 0 && !Double.isNaN(last) ? last / first - 1 : 0;
        }

        public boolean up() {
            return change() >= 0;
        }

        public boolean isEmpty() {
            return Double.isNaN(last);
        }
    }

    private BlockChart() {
    }

    /**
     * @param periods oldest first; null = no prices in that period
     * @param before  the last price before the first period (NaN if none)
     * @param rows    height of the chart in cells
     */
    public static Layout layout(List<Candle> periods, double before, int rows) {
        int n = periods.size();
        double[] close = new double[n];
        boolean[] carried = new boolean[n];
        double prev = before;
        double min = Double.POSITIVE_INFINITY, max = Double.NEGATIVE_INFINITY;
        double first = Double.NaN, last = Double.NaN;
        for (int i = 0; i < n; i++) {
            Candle c = periods.get(i);
            if (c != null) {
                close[i] = c.close();
                if (Double.isNaN(first)) first = Double.isNaN(before) ? c.open() : before;
            } else {
                close[i] = prev;
                carried[i] = !Double.isNaN(prev);
            }
            if (!Double.isNaN(close[i])) {
                min = Math.min(min, close[i]);
                max = Math.max(max, close[i]);
                last = close[i];
            }
            prev = close[i];
        }
        if (Double.isNaN(first)) first = before;
        List<Column> columns = new ArrayList<>(n);
        if (Double.isNaN(last)) {
            for (int i = 0; i < n; i++) columns.add(new Column(periods.get(i), Double.NaN, 0, 0, false));
            return new Layout(columns, rows, Double.NaN, Double.NaN, Double.NaN, Double.NaN);
        }
        // Keep a minimum range around the middle, so small moves look small.
        double mid = (min + max) / 2, half = Math.max((max - min) / 2, mid * MIN_RANGE / 2);
        min = mid - half;
        max = mid + half;
        double previous = first;
        for (int i = 0; i < n; i++) {
            double c = close[i];
            int level = 0;
            double change = 0;
            if (!Double.isNaN(c)) {
                level = rows <= 1 ? 1 : 1 + (int) Math.round((c - min) / (max - min) * (rows - 1));
                level = Math.max(1, Math.min(rows, level));
                change = previous > 0 && !Double.isNaN(previous) ? c / previous - 1 : 0;
                previous = c;
            }
            columns.add(new Column(periods.get(i), c, change, level, carried[i]));
        }
        return new Layout(columns, rows, min, max, first, last);
    }
}
