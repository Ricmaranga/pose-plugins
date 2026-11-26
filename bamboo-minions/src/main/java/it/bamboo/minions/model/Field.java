package it.bamboo.minions.model;

import it.bamboo.core.util.BlockPos;

import java.util.ArrayList;
import java.util.List;

/**
 * A minion's field: the square of blocks around it, at its own height, minus the block it stands in. Crops grow in
 * those blocks; the soil is the layer under them.
 */
public final class Field {

    private Field() {
    }

    /** The spots as {dx, dz} from the minion, row by row. */
    public static List<int[]> offsets(int radius) {
        List<int[]> out = new ArrayList<>();
        for (int dz = -radius; dz <= radius; dz++) {
            for (int dx = -radius; dx <= radius; dx++) {
                if (dx != 0 || dz != 0) out.add(new int[]{dx, dz});
            }
        }
        return out;
    }

    /** Spots in a field: 24 for radius 2 (a 5×5 square). */
    public static int size(int radius) {
        int side = 2 * radius + 1;
        return side * side - 1;
    }

    /** The side of the square, e.g. 5 for radius 2. */
    public static int side(int radius) {
        return 2 * radius + 1;
    }

    /** Whether two minions at these places would share field blocks (same height, squares overlapping). */
    public static boolean overlaps(BlockPos a, BlockPos b, int radius) {
        return a.world().equals(b.world()) && a.y() == b.y()
                && Math.abs(a.x() - b.x()) <= 2 * radius && Math.abs(a.z() - b.z()) <= 2 * radius;
    }

    /** Whether the block at x, y, z is one of the field's crop spots or the soil under one. */
    public static boolean contains(BlockPos minion, int radius, int x, int y, int z) {
        int dx = x - minion.x(), dz = z - minion.z();
        if (Math.abs(dx) > radius || Math.abs(dz) > radius) return false;
        if (y == minion.y()) return dx != 0 || dz != 0;
        return y == minion.y() - 1 && (dx != 0 || dz != 0);
    }
}
