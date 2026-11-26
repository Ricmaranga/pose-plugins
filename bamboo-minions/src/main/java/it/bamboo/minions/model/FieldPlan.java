package it.bamboo.minions.model;

import org.bukkit.Material;

import java.util.Arrays;
import java.util.List;
import java.util.Set;

/**
 * What grows on each spot of a minion's field, by the vanilla rules of its crop ({@link Growth}): farmland crops on
 * every wet farmland spot, sugar cane where water is right next to its block, cactus on every other spot with nothing
 * right next to it, and melons and pumpkins as rows of stems, each growing its fruit on a free spot beside it.
 * <p>
 * Spots are numbered like {@link Field#offsets}.
 */
public final class FieldPlan {

    /** {@link #at} for a spot where nothing grows. */
    public static final int NOTHING = -2;
    /** {@link #at} for a crop, or a stem with no room for its fruit. A stem with room gives its fruit's spot instead. */
    public static final int PLANT = -1;

    /**
     * What the minion finds at one spot.
     *
     * @param air         nothing is in the spot itself
     * @param soil        the block under it
     * @param wet         water within 4 blocks of the soil, at its height or one above (what keeps farmland wet)
     * @param waterBeside water right next to the soil block (what sugar cane needs)
     * @param blockBeside a solid block right next to the spot (a cactus there would break)
     */
    public record Ground(boolean air, Material soil, boolean wet, boolean waterBeside, boolean blockBeside) {
    }

    private final int[] spots;
    private final int usable, dry, cramped;

    private FieldPlan(int[] spots, int usable, int dry, int cramped) {
        this.spots = spots;
        this.usable = usable;
        this.dry = dry;
        this.cramped = cramped;
    }

    /**
     * @param soil   the type's soil ({@link MinionType#soil()}: already only blocks the crop grows on)
     * @param ground one per spot, like {@link Field#offsets}; null = not known (in an unloaded chunk)
     */
    public static FieldPlan of(Growth growth, Set<Material> soil, boolean needsWater, int radius, Ground[] ground) {
        List<int[]> offsets = Field.offsets(radius);
        if (ground.length != offsets.size()) throw new IllegalArgumentException("one ground per spot");
        return switch (growth) {
            case STEM -> {
                // Rows of stems along x or along z: whichever fits the field better (rows along x if it's all farmland).
                FieldPlan rows = stems(needsWater, radius, offsets, ground, true);
                FieldPlan columns = stems(needsWater, radius, offsets, ground, false);
                yield columns.usable > rows.usable ? columns : rows;
            }
            case CACTUS -> {
                // Every other spot, as a checkerboard: two cacti side by side would break each other.
                FieldPlan even = cactus(soil, offsets, ground, 0), odd = cactus(soil, offsets, ground, 1);
                yield odd.usable > even.usable ? odd : even;
            }
            default -> each(growth, soil, needsWater, ground);
        };
    }

    /** The most spots a field this size can give the crop: all of them for most crops, fewer for cactus and stems. */
    public static int capacity(Growth growth, Set<Material> soil, int radius) {
        Material ideal = growth == Growth.STEM || soil.isEmpty() ? Material.FARMLAND : soil.iterator().next();
        Ground[] ground = new Ground[Field.size(radius)];
        Arrays.fill(ground, new Ground(true, ideal, true, true, false));
        return of(growth, soil, true, radius, ground).usable();
    }

    /** {@link #NOTHING}, {@link #PLANT} or, for a stem with room, the spot its fruit grows on. */
    public int at(int spot) {
        return spots[spot];
    }

    /** Spots that give harvests: crops, and stems with room for their fruit. */
    public int usable() {
        return usable;
    }

    /** Spots that only miss water (farmland that isn't wet, sugar cane soil with no water beside it). */
    public int dry() {
        return dry;
    }

    /** Spots that only miss room: a stem with no free spot beside it, a cactus next to a block. */
    public int cramped() {
        return cramped;
    }

    // ------------------------------------------------------------------ the crops

    /** A crop on every spot with the right soil (and water). */
    private static FieldPlan each(Growth growth, Set<Material> soil, boolean needsWater, Ground[] ground) {
        int[] spots = new int[ground.length];
        int usable = 0, dry = 0;
        for (int i = 0; i < spots.length; i++) {
            Ground g = ground[i];
            spots[i] = NOTHING;
            if (g == null || !g.air() || !soil.contains(g.soil())) continue;
            boolean watered = !needsWater || switch (growth) {
                case CANE -> g.waterBeside();
                case CROP, ANY -> g.soil() != Material.FARMLAND || g.wet();
                default -> true;
            };
            if (!watered) {
                dry++;
                continue;
            }
            spots[i] = PLANT;
            usable++;
        }
        return new FieldPlan(spots, usable, dry, 0);
    }

    /** Cacti on the spots where {@code (dx + dz) % 2 == parity}, unless a block is right next to one. */
    private static FieldPlan cactus(Set<Material> soil, List<int[]> offsets, Ground[] ground, int parity) {
        int[] spots = new int[ground.length];
        int usable = 0, cramped = 0;
        for (int i = 0; i < spots.length; i++) {
            int[] o = offsets.get(i);
            Ground g = ground[i];
            spots[i] = NOTHING;
            if (((o[0] + o[1]) & 1) != parity || g == null || !g.air() || !soil.contains(g.soil())) continue;
            if (g.blockBeside()) {
                cramped++;
                continue;
            }
            spots[i] = PLANT;
            usable++;
        }
        return new FieldPlan(spots, usable, 0, cramped);
    }

    /**
     * Melons and pumpkins. The rows on the field's edges are for fruit, then rows of stems and rows of fruit alternate
     * towards the minion, so every row of stems has a fruit row on both sides. A stem needs wet farmland; its fruit
     * takes a free spot beside it (the outer side first), on farmland or dirt. A spot meant for a stem that can't hold
     * one (dirt, dry farmland) can still hold a fruit.
     *
     * @param alongX the rows run along x (one row per z), else along z
     */
    private static FieldPlan stems(boolean needsWater, int radius, List<int[]> offsets, Ground[] ground, boolean alongX) {
        int n = offsets.size(), side = 2 * radius + 1;
        int[][] index = new int[side][side]; // [dx + radius][dz + radius] → spot; -1 for the minion's own block
        for (int[] column : index) Arrays.fill(column, -1);
        for (int i = 0; i < n; i++) index[offsets.get(i)[0] + radius][offsets.get(i)[1] + radius] = i;

        boolean[] stem = new boolean[n], fruit = new boolean[n];
        int dry = 0;
        for (int i = 0; i < n; i++) {
            Ground g = ground[i];
            if (g == null || !g.air()) continue;
            int row = alongX ? offsets.get(i)[1] : offsets.get(i)[0];
            boolean stemRow = ((radius - Math.abs(row)) & 1) == 1, farmland = g.soil() == Material.FARMLAND;
            if (stemRow && farmland && (!needsWater || g.wet())) {
                stem[i] = true;
                continue;
            }
            if (stemRow && farmland) dry++; // a stem with water
            fruit[i] = Growth.isFruitSoil(g.soil());
        }

        int[] spots = new int[n];
        Arrays.fill(spots, NOTHING);
        boolean[] taken = new boolean[n];
        int usable = 0, cramped = 0;
        for (int i = 0; i < n; i++) {
            if (!stem[i]) continue;
            int dx = offsets.get(i)[0], dz = offsets.get(i)[1], row = alongX ? dz : dx, out = row > 0 ? 1 : -1;
            int[][] tries = alongX
                    ? new int[][]{{0, out}, {0, -out}, {-1, 0}, {1, 0}}
                    : new int[][]{{out, 0}, {-out, 0}, {0, -1}, {0, 1}};
            spots[i] = PLANT;
            for (int[] t : tries) {
                int x = dx + t[0] + radius, z = dz + t[1] + radius;
                if (x < 0 || z < 0 || x >= side || z >= side) continue;
                int j = index[x][z];
                if (j >= 0 && fruit[j] && !taken[j]) {
                    taken[j] = true;
                    spots[i] = j;
                    break;
                }
            }
            if (spots[i] >= 0) usable++;
            else cramped++;
        }
        return new FieldPlan(spots, usable, dry, cramped);
    }
}
