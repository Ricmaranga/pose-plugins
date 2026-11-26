package it.bamboo.minions.model;

import it.bamboo.core.util.BlockPos;

import java.util.ArrayList;
import java.util.List;

/**
 * A minion's field: the square of blocks around it, at its own height, minus the block it stands in. Crops grow in
 * those blocks; the soil is the layer under them.
 */
public final class Field {

    /** How far water keeps farmland wet, sideways (in vanilla: 4 blocks, at the farmland's height or one above). */
    public static final int WATER_REACH = 4;

    private Field() {
    }

    /**
     * Whether the farmland at {dx, dz} from the minion is wet: water within {@link #WATER_REACH} blocks of it.
     *
     * @param water a column per block around the minion, {@code water[dx + span][dz + span]}: true = water in it
     * @param span  how far the grid reaches from the minion (radius + {@link #WATER_REACH} covers every spot)
     */
    public static boolean wet(boolean[][] water, int span, int dx, int dz) {
        for (int x = dx - WATER_REACH; x <= dx + WATER_REACH; x++) {
            int ix = x + span;
            if (ix < 0 || ix >= water.length) continue;
            for (int z = dz - WATER_REACH; z <= dz + WATER_REACH; z++) {
                int iz = z + span;
                if (iz >= 0 && iz < water[ix].length && water[ix][iz]) return true;
            }
        }
        return false;
    }

    /**
     * Whether water is right next to the block at {dx, dz} from the minion (what sugar cane needs next to its soil).
     *
     * @param water a column per block around the minion, {@code water[dx + span][dz + span]}; span at least radius + 1
     */
    public static boolean beside(boolean[][] water, int span, int dx, int dz) {
        int x = dx + span, z = dz + span;
        return water[x - 1][z] || water[x + 1][z] || water[x][z - 1] || water[x][z + 1];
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
