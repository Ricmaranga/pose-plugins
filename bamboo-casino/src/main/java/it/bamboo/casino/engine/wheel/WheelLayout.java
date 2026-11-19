package it.bamboo.casino.engine.wheel;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.random.RandomGenerator;

/**
 * The wheel of fortune: a ring of cells, each showing a segment. The light stops on every cell with the same chance,
 * so a segment's odds are simply how many cells it has.
 */
public final class WheelLayout {

    /** @param multiplier share of the bet paid back (0 = lose, 2 = double) */
    public record Segment(String id, double multiplier, String material, String name) {
    }

    private final List<Segment> cells;

    /**
     * @param pattern segments in clockwise order; repeated until all {@code size} cells are filled
     */
    public WheelLayout(List<Segment> pattern, int size) {
        if (pattern.isEmpty()) throw new IllegalArgumentException("the wheel needs at least one segment");
        List<Segment> out = new ArrayList<>(size);
        for (int i = 0; i < size; i++) out.add(pattern.get(i % pattern.size()));
        this.cells = Collections.unmodifiableList(out);
    }

    public List<Segment> cells() {
        return cells;
    }

    public int size() {
        return cells.size();
    }

    public Segment cell(int index) {
        return cells.get(Math.floorMod(index, cells.size()));
    }

    public int spin(RandomGenerator rng) {
        return rng.nextInt(cells.size());
    }

    public double rtp() {
        double sum = 0;
        for (Segment s : cells) sum += s.multiplier();
        return sum / cells.size();
    }

    /** How many cells show {@code segmentId}. */
    public int count(String segmentId) {
        int n = 0;
        for (Segment s : cells) if (s.id().equals(segmentId)) n++;
        return n;
    }

    /** Distinct segments in first-seen order (for the legend). */
    public List<Segment> distinct() {
        List<Segment> out = new ArrayList<>();
        for (Segment s : cells) if (!out.contains(s)) out.add(s);
        return out;
    }
}
