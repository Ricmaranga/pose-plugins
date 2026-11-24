package it.bamboo.stocks.market;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;

/**
 * A stock's past prices at three resolutions: one candle per minute for about a day, per hour for about two months
 * and per day for about two years. Every recorded price updates the current candle of each. Charts ask for
 * {@link #view columns} of any length that is a whole number of minutes; they are merged from the finest resolution
 * that reaches back far enough. Main thread only; saving formats a {@link #snapshot()}.
 */
public final class PriceHistory {

    public static final long MINUTE = 60_000L;
    public static final long HOUR = 60 * MINUTE;
    public static final long DAY = 24 * HOUR;

    /** A resolution: candles of {@code length} ms, at most {@code capacity} of them. */
    public record Level(long length, int capacity) {
        public long span() {
            return length * capacity;
        }
    }

    public static final List<Level> LEVELS = List.of(new Level(MINUTE, 1500), new Level(HOUR, 1500), new Level(DAY, 800));

    /**
     * Columns of a chart, oldest first ({@code null} = no price in that period), with the time the first one starts
     * and the last price before it ({@code NaN} if there is none).
     */
    public record View(List<Candle> columns, long column, long firstStart, double before) {
        public long end() {
            return firstStart + column * columns.size();
        }
    }

    private final List<ArrayDeque<Candle>> levels = new ArrayList<>();

    public PriceHistory() {
        for (int i = 0; i < LEVELS.size(); i++) levels.add(new ArrayDeque<>());
    }

    /** Records the price at {@code time}. A time older than the last candle of a level is ignored there. */
    public void record(long time, double price) {
        for (int i = 0; i < LEVELS.size(); i++) {
            Level l = LEVELS.get(i);
            ArrayDeque<Candle> q = levels.get(i);
            long start = time - Math.floorMod(time, l.length());
            Candle last = q.peekLast();
            if (last != null && last.start() == start) {
                q.pollLast();
                q.addLast(last.with(price));
            } else if (last == null || start > last.start()) {
                // A new period opens where the last one closed, so no move is lost between two candles.
                double open = last == null ? price : last.close();
                q.addLast(new Candle(start, open, Math.max(open, price), Math.min(open, price), price));
                while (q.size() > l.capacity()) q.pollFirst();
            }
        }
    }

    public boolean isEmpty() {
        return levels.get(0).isEmpty() && levels.get(1).isEmpty() && levels.get(2).isEmpty();
    }

    /** The last price recorded, or NaN. */
    public double last() {
        long best = Long.MIN_VALUE;
        double price = Double.NaN;
        for (ArrayDeque<Candle> q : levels) {
            Candle c = q.peekLast();
            if (c != null && c.start() >= best) {
                best = c.start();
                price = c.close();
            }
        }
        return price;
    }

    /** When the oldest price still kept was recorded, or {@link Long#MAX_VALUE} when there is none. */
    public long oldest() {
        long oldest = Long.MAX_VALUE;
        for (ArrayDeque<Candle> q : levels) {
            Candle c = q.peekFirst();
            if (c != null) oldest = Math.min(oldest, c.start());
        }
        return oldest;
    }

    /** The price at {@code time}: the close of the last candle that started by then, or the very first price if none did. */
    public double priceAt(long time) {
        for (ArrayDeque<Candle> q : levels) {
            Candle first = q.peekFirst();
            if (first == null || first.start() > time) continue;
            Iterator<Candle> it = q.descendingIterator();
            while (it.hasNext()) {
                Candle c = it.next();
                if (c.start() <= time) return c.close();
            }
        }
        Candle oldest = null;
        for (ArrayDeque<Candle> q : levels) {
            Candle c = q.peekFirst();
            if (c != null && (oldest == null || c.start() < oldest.start())) oldest = c;
        }
        return oldest == null ? Double.NaN : oldest.open();
    }

    /**
     * {@code count} columns of {@code column} ms. The newest ends with the current minute (the current hour or day for
     * columns built from hours or days), moved {@code back} columns into the past.
     */
    public View view(long now, long column, int count, int back) {
        int li = pick(column, column * ((long) count + Math.max(0, back)));
        long unit = LEVELS.get(li).length();
        long end = (Math.floorDiv(now, unit) + 1) * unit - (long) Math.max(0, back) * column;
        long first = end - (long) count * column;
        Candle[] out = new Candle[count];
        double before = Double.NaN;
        for (Candle c : levels.get(li)) {
            if (c.start() < first) {
                before = c.close();
                continue;
            }
            if (c.start() >= end) break;
            int i = (int) ((c.start() - first) / column);
            out[i] = out[i] == null ? c.at(first + i * column) : out[i].merge(c);
        }
        return new View(Arrays.asList(out), column, first, before);
    }

    /**
     * The finest resolution whose candles fit the column a whole number of times and that reaches back over
     * {@code span}; the coarsest fitting one if none reaches that far.
     */
    public static int pick(long column, long span) {
        int best = 0;
        for (int i = 0; i < LEVELS.size(); i++) {
            Level l = LEVELS.get(i);
            if (column % l.length() != 0) continue;
            best = i;
            if (l.span() >= span) return i;
        }
        return best;
    }

    // ------------------------------------------------------------------ saving

    /** A copy of every candle, per resolution (finest first), for saving in the background. */
    public List<List<Candle>> snapshot() {
        List<List<Candle>> out = new ArrayList<>(levels.size());
        for (ArrayDeque<Candle> q : levels) out.add(new ArrayList<>(q));
        return out;
    }

    /** Text form: a {@code level,<length>} line before each resolution, then {@code start,open,high,low,close}. */
    public static String format(List<List<Candle>> snapshot, String header) {
        StringBuilder sb = new StringBuilder(64 + snapshot.stream().mapToInt(List::size).sum() * 48);
        if (header != null) sb.append("# ").append(header).append('\n');
        for (int i = 0; i < snapshot.size() && i < LEVELS.size(); i++) {
            sb.append("level,").append(LEVELS.get(i).length()).append('\n');
            for (Candle c : snapshot.get(i)) {
                sb.append(c.start()).append(',').append(num(c.open())).append(',').append(num(c.high())).append(',')
                        .append(num(c.low())).append(',').append(num(c.close())).append('\n');
            }
        }
        return sb.toString();
    }

    private static String num(double v) {
        // Six significant digits are plenty for a chart; keeps the files small.
        return Double.toString(Double.parseDouble(String.format(java.util.Locale.ROOT, "%.6g", v)));
    }

    /** Reads {@link #format} text. Unreadable lines and unknown resolutions are skipped. */
    public static PriceHistory parse(String text) {
        PriceHistory h = new PriceHistory();
        int level = -1;
        for (String raw : text.split("\n")) {
            String line = raw.trim();
            if (line.isEmpty() || line.startsWith("#")) continue;
            String[] p = line.split(",");
            try {
                if (p[0].equals("level")) {
                    long length = Long.parseLong(p[1]);
                    level = -1;
                    for (int i = 0; i < LEVELS.size(); i++) if (LEVELS.get(i).length() == length) level = i;
                    continue;
                }
                if (level < 0 || p.length < 5) continue;
                Candle c = new Candle(Long.parseLong(p[0]), Double.parseDouble(p[1]), Double.parseDouble(p[2]),
                        Double.parseDouble(p[3]), Double.parseDouble(p[4]));
                if (!(c.close() > 0) || !Double.isFinite(c.close())) continue;
                ArrayDeque<Candle> q = h.levels.get(level);
                Candle last = q.peekLast();
                if (last == null || c.start() > last.start()) q.addLast(c);
            } catch (RuntimeException ignored) {
                // a damaged line: skip it
            }
        }
        for (int i = 0; i < LEVELS.size(); i++) {
            ArrayDeque<Candle> q = h.levels.get(i);
            while (q.size() > LEVELS.get(i).capacity()) q.pollFirst();
        }
        return h;
    }
}
