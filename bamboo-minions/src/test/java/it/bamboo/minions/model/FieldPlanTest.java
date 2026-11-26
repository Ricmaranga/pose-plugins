package it.bamboo.minions.model;

import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Where crops go in a field: the vanilla rules of each crop. */
class FieldPlanTest {

    private static final Set<Material> FARMLAND = Set.of(Material.FARMLAND);
    private static final Set<Material> SAND = Set.of(Material.SAND, Material.RED_SAND);

    /** A field of radius r where {@code at(dx, dz)} tells what each spot is. */
    private static FieldPlan.Ground[] field(int radius, BiFunction<Integer, Integer, FieldPlan.Ground> at) {
        List<int[]> offsets = Field.offsets(radius);
        FieldPlan.Ground[] out = new FieldPlan.Ground[offsets.size()];
        for (int i = 0; i < out.length; i++) out[i] = at.apply(offsets.get(i)[0], offsets.get(i)[1]);
        return out;
    }

    private static FieldPlan.Ground ground(Material soil, boolean wet) {
        return new FieldPlan.Ground(true, soil, wet, false, false);
    }

    private static final FieldPlan.Ground STONE_IN_THE_WAY = new FieldPlan.Ground(false, Material.FARMLAND, true, false, false);

    private static int spot(int radius, int dx, int dz) {
        List<int[]> offsets = Field.offsets(radius);
        for (int i = 0; i < offsets.size(); i++) if (offsets.get(i)[0] == dx && offsets.get(i)[1] == dz) return i;
        throw new IllegalArgumentException(dx + "," + dz);
    }

    // ------------------------------------------------------------------ crops

    @Test
    void wheatGrowsOnlyOnWetFarmland() {
        FieldPlan.Ground[] g = field(2, (dx, dz) -> dx < 0 ? ground(Material.DIRT, true)
                : dx == 0 ? ground(Material.FARMLAND, false) : ground(Material.FARMLAND, true));
        FieldPlan p = FieldPlan.of(Growth.CROP, FARMLAND, true, 2, g);
        assertEquals(FieldPlan.NOTHING, p.at(spot(2, -1, 0)), "dirt");
        assertEquals(FieldPlan.NOTHING, p.at(spot(2, 0, 1)), "dry farmland");
        assertEquals(FieldPlan.PLANT, p.at(spot(2, 1, 0)), "wet farmland");
        assertEquals(10, p.usable());
        assertEquals(4, p.dry(), "the dry farmland in the middle column");
        assertEquals(14, FieldPlan.of(Growth.CROP, FARMLAND, false, 2, g).usable(), "field.needs-water: false");
    }

    @Test
    void anOldMinionsYmlWithDirtForWheatFarmsOnlyFarmland() throws Exception {
        YamlConfiguration yml = new YamlConfiguration();
        yml.loadFromString("""
                types:
                  wheat:
                    crop: WHEAT
                    soil: [FARMLAND, DIRT, GRASS_BLOCK]
                    till: true
                    drops: [{item: WHEAT, amount: 1}]
                  melon:
                    crop: MELON
                    soil: [FARMLAND, DIRT, GRASS_BLOCK]
                    drops: [{item: MELON_SLICE, amount: 3-7}]
                  cactus:
                    crop: CACTUS
                    soil: [STONE]
                    drops: [{item: CACTUS, amount: 1}]
                tiers:
                  1: {seconds: 30, storage: 128}
                """);
        List<String> warnings = new ArrayList<>();
        Logger log = Logger.getAnonymousLogger();
        log.setUseParentHandlers(false);
        log.addHandler(new Handler() {
            @Override
            public void publish(LogRecord r) {
                warnings.add(r.getMessage());
            }

            @Override
            public void flush() {
            }

            @Override
            public void close() {
            }
        });
        MinionCatalog c = MinionCatalog.read(yml, log);
        assertEquals(FARMLAND, c.type("wheat").soil());
        assertEquals(FARMLAND, c.type("melon").soil(), "the stems go on the farmland");
        assertEquals(List.of(Material.SAND, Material.RED_SAND), List.copyOf(c.type("cactus").soil()), "nothing it grows on: the default");
        assertEquals(1, warnings.size(), "one line for all of them: " + warnings);
        assertTrue(warnings.get(0).contains("wheat (DIRT, GRASS_BLOCK)"), warnings.get(0));
        assertTrue(warnings.get(0).contains("cactus (STONE)"), warnings.get(0));
        assertFalse(warnings.get(0).contains("melon"), "melons grow on dirt, next to their stems");
    }

    @Test
    void sugarCaneNeedsWaterRightNextToItsBlock() {
        FieldPlan.Ground[] g = field(2, (dx, dz) -> new FieldPlan.Ground(true, Material.SAND, false, Math.abs(dx) + Math.abs(dz) == 1, false));
        FieldPlan p = FieldPlan.of(Growth.CANE, SAND, true, 2, g);
        assertEquals(4, p.usable(), "the 4 spots around the water block under the minion");
        assertEquals(20, p.dry());
        assertEquals(FieldPlan.PLANT, p.at(spot(2, 0, -1)));
        assertEquals(FieldPlan.NOTHING, p.at(spot(2, 1, 1)));
        assertEquals(24, FieldPlan.of(Growth.CANE, SAND, false, 2, g).usable(), "field.needs-water: false");
    }

    @Test
    void waterRightNextToABlock() {
        int span = 3; // radius 2 + 1
        boolean[][] water = new boolean[2 * span + 1][2 * span + 1];
        water[span][span] = true; // under the minion
        assertTrue(Field.beside(water, span, 1, 0));
        assertTrue(Field.beside(water, span, 0, -1));
        assertFalse(Field.beside(water, span, 1, 1), "diagonally isn't next to it");
        assertFalse(Field.beside(water, span, 2, 0));
        assertFalse(Field.beside(water, span, 0, 0), "on the water itself");
    }

    @Test
    void cactusGrowsOnEveryOtherSpotAwayFromBlocks() {
        FieldPlan p = FieldPlan.of(Growth.CACTUS, SAND, true, 2, field(2, (dx, dz) -> ground(Material.SAND, false)));
        assertEquals(12, p.usable());
        for (int[] o : Field.offsets(2)) {
            boolean cactus = p.at(spot(2, o[0], o[1])) == FieldPlan.PLANT;
            assertEquals(((o[0] + o[1]) & 1) == 0, cactus, o[0] + "," + o[1]);
        }
        // A wall along one side: the other checkerboard loses 2 cacti to it instead of 3. And the checkerboard that fits
        // the sand when it's only on the other squares.
        FieldPlan walled = FieldPlan.of(Growth.CACTUS, SAND, true, 2,
                field(2, (dx, dz) -> new FieldPlan.Ground(true, Material.SAND, false, false, dx == 2)));
        assertEquals(10, walled.usable());
        assertEquals(2, walled.cramped());
        assertEquals(FieldPlan.NOTHING, walled.at(spot(2, 2, 1)), "next to the wall");
        FieldPlan odd = FieldPlan.of(Growth.CACTUS, SAND, true, 2,
                field(2, (dx, dz) -> ground(((dx + dz) & 1) == 1 ? Material.SAND : Material.STONE, false)));
        assertEquals(12, odd.usable());
        assertEquals(FieldPlan.PLANT, odd.at(spot(2, 0, 1)));
    }

    // ------------------------------------------------------------------ melons and pumpkins

    @Test
    void melonsGetRowsOfStemsWithTheRowsBetweenLeftFree() {
        FieldPlan p = FieldPlan.of(Growth.STEM, FARMLAND, true, 2, field(2, (dx, dz) -> ground(Material.FARMLAND, true)));
        assertEquals(10, p.usable());
        assertEquals(0, p.cramped());
        for (int dx = -2; dx <= 2; dx++) {
            // Stems in the rows next to the minion, each growing its melon on the outer row.
            assertEquals(spot(2, dx, -2), p.at(spot(2, dx, -1)));
            assertEquals(spot(2, dx, 2), p.at(spot(2, dx, 1)));
            assertEquals(FieldPlan.NOTHING, p.at(spot(2, dx, -2)), "a fruit spot holds no stem");
            assertEquals(FieldPlan.NOTHING, p.at(spot(2, dx, 2)));
            if (dx != 0) assertEquals(FieldPlan.NOTHING, p.at(spot(2, dx, 0)), "the minion's row stays free");
        }
    }

    @Test
    void everyFieldSizeHasRoomForEveryStem() {
        assertEquals(2, FieldPlan.capacity(Growth.STEM, FARMLAND, 1));
        assertEquals(10, FieldPlan.capacity(Growth.STEM, FARMLAND, 2));
        assertEquals(20, FieldPlan.capacity(Growth.STEM, FARMLAND, 3));
        assertEquals(36, FieldPlan.capacity(Growth.STEM, FARMLAND, 4));
        for (int r = 1; r <= 4; r++) {
            FieldPlan p = FieldPlan.of(Growth.STEM, FARMLAND, true, r, field(r, (dx, dz) -> ground(Material.FARMLAND, true)));
            assertEquals(0, p.cramped(), "radius " + r + ": no stem without room");
            Set<Integer> fruit = new java.util.HashSet<>();
            for (int i = 0; i < Field.size(r); i++) if (p.at(i) >= 0) assertTrue(fruit.add(p.at(i)), "one fruit per spot");
        }
        assertEquals(24, FieldPlan.capacity(Growth.CROP, FARMLAND, 2));
        assertEquals(12, FieldPlan.capacity(Growth.CACTUS, SAND, 2));
    }

    @Test
    void stemRowsFollowTheFieldThePlayerBuilt() {
        // Farmland in the two columns beside the minion, dirt for the melons everywhere else: rows along z.
        FieldPlan p = FieldPlan.of(Growth.STEM, FARMLAND, true, 2,
                field(2, (dx, dz) -> ground(Math.abs(dx) == 1 ? Material.FARMLAND : Material.DIRT, true)));
        assertEquals(10, p.usable());
        assertEquals(spot(2, -2, 0), p.at(spot(2, -1, 0)), "its melon on the outer column");
        assertEquals(spot(2, 2, -2), p.at(spot(2, 1, -2)));
    }

    @Test
    void aStemWithoutAFreeSpotBesideItHasNoRoom() {
        FieldPlan p = FieldPlan.of(Growth.STEM, FARMLAND, true, 2,
                field(2, (dx, dz) -> dx == 0 && dz == -1 ? ground(Material.FARMLAND, true) : STONE_IN_THE_WAY));
        assertEquals(FieldPlan.PLANT, p.at(spot(2, 0, -1)), "a stem with no melon");
        assertEquals(0, p.usable());
        assertEquals(1, p.cramped());
    }

    @Test
    void stemsNeedWetFarmland() {
        FieldPlan p = FieldPlan.of(Growth.STEM, FARMLAND, true, 2, field(2, (dx, dz) -> ground(Material.FARMLAND, false)));
        assertEquals(0, p.usable());
        assertEquals(10, p.dry());
        assertEquals(10, FieldPlan.of(Growth.STEM, FARMLAND, false, 2, field(2, (dx, dz) -> ground(Material.FARMLAND, false))).usable());
    }

    @Test
    void cropsByName() {
        assertEquals(Growth.CROP, Growth.of(Material.WHEAT));
        assertEquals(Growth.STEM, Growth.of(Material.PUMPKIN));
        assertEquals(Growth.STEM, Growth.of(Material.MELON_STEM));
        assertEquals(Material.MELON, Growth.fruit(Material.ATTACHED_MELON_STEM));
        assertEquals(Material.ATTACHED_PUMPKIN_STEM, Growth.attachedStem(Material.PUMPKIN));
        assertEquals(Growth.CANE, Growth.of(Material.SUGAR_CANE));
        assertEquals(Growth.ANY, Growth.of(Material.BAMBOO));
        assertTrue(Growth.isFruitSoil(Material.GRASS_BLOCK));
        assertFalse(Growth.isFruitSoil(Material.SAND));
    }
}
