package it.bamboo.stocks.chart;

import java.util.ArrayList;
import java.util.List;

/**
 * A small chart drawn with text blocks, for item tooltips. Each value is a column; each line of text holds two steps
 * (a full block, or a lower half block for the top step), so {@code lines} lines give {@code 2 × lines} heights.
 * The top step of a column is in the bright colour, the rest in the fill colour, and empty cells are blocks in a
 * colour that disappears on the tooltip background (every character must have the same width to keep the columns
 * straight, and a space is narrower than a block).
 */
public final class MiniChart {

    /**
     * @param full  a full block ("█")
     * @param half  a lower half block ("▄")
     * @param up    colour codes for a rising chart: bright and fill
     * @param down  the same for a falling chart
     * @param empty colour of empty cells
     */
    public record Style(String full, String half, String up, String upFill, String down, String downFill, String empty) {
        public static final Style DEFAULT = new Style("█", "▄", "&a", "&2", "&c", "&4", "&0");
    }

    private MiniChart() {
    }

    /**
     * @param values oldest first; NaN = no price yet (an empty column)
     * @param up     colours of a rising chart
     */
    public static List<String> render(List<Double> values, int lines, boolean up, Style style) {
        int rows = Math.max(1, lines), steps = rows * 2;
        double min = Double.POSITIVE_INFINITY, max = Double.NEGATIVE_INFINITY;
        for (double v : values) {
            if (Double.isNaN(v)) continue;
            min = Math.min(min, v);
            max = Math.max(max, v);
        }
        int[] height = new int[values.size()];
        if (min <= max) {
            double mid = (min + max) / 2, half = Math.max((max - min) / 2, Math.abs(mid) * BlockChart.MIN_RANGE / 2);
            double lo = mid - half, hi = mid + half;
            for (int i = 0; i < height.length; i++) {
                double v = values.get(i);
                if (Double.isNaN(v)) continue;
                int h = hi > lo ? 1 + (int) Math.round((v - lo) / (hi - lo) * (steps - 1)) : rows;
                height[i] = Math.max(1, Math.min(steps, h));
            }
        }
        String bright = up ? style.up() : style.down(), fill = up ? style.upFill() : style.downFill();
        List<String> out = new ArrayList<>(rows);
        for (int line = 0; line < rows; line++) {
            int band = rows - 1 - line; // 0 = the bottom line
            StringBuilder sb = new StringBuilder();
            String color = null;
            for (int h : height) {
                String c, ch;
                if (h >= 2 * band + 2) {
                    c = h == 2 * band + 2 ? bright : fill;
                    ch = style.full();
                } else if (h == 2 * band + 1) {
                    c = bright;
                    ch = style.half();
                } else {
                    c = style.empty();
                    ch = style.full();
                }
                if (!c.equals(color)) {
                    sb.append(c);
                    color = c;
                }
                sb.append(ch);
            }
            out.add(sb.toString());
        }
        return out;
    }
}
