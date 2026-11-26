package it.bamboo.minions.model;

import it.bamboo.core.util.BlockPos;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProductionTest {

    private static final List<Drop> ONE_WHEAT = List.of(new Drop(Material.WHEAT, 1, 1, 1));

    private static Minion minion() {
        Minion m = new Minion(UUID.randomUUID(), UUID.randomUUID(), "Steve", "wheat", 1,
                new BlockPos(UUID.randomUUID(), 0, 64, 0), 0, new Storage());
        m.spots(24);
        return m;
    }

    private static Production.Rules rules(int capacity, boolean autoSell, double price, long maxAwayMs) {
        return new Production.Rules(30, capacity, ONE_WHEAT, autoSell, 0.5, item -> price, maxAwayMs, Recipes.NONE, Set.of());
    }

    /** The shipped recipes: potatoes and cactus smelt, wheat, melon slices and nether wart pack into blocks. */
    private static final Recipes VANILLA = new Recipes(
            Map.of(Material.POTATO, Material.BAKED_POTATO, Material.CACTUS, Material.GREEN_DYE),
            Map.of(Material.WHEAT, new Recipes.Compact(Material.HAY_BLOCK, 9),
                    Material.MELON_SLICE, new Recipes.Compact(Material.MELON, 9),
                    Material.NETHER_WART, new Recipes.Compact(Material.NETHER_WART_BLOCK, 9)));

    private static Production.Rules crafting(List<Drop> drops, int capacity, Recipes recipes) {
        return new Production.Rules(30, capacity, drops, false, 1, item -> 0, 0, recipes, Set.of());
    }

    private static Production.Result advance(Minion m, long now, Production.Rules rules) {
        return Production.advance(m, now, false, rules, new SplittableRandom(1));
    }

    @Test
    void harvestsFollowTheClock() {
        Minion m = minion();
        Production.Result r = advance(m, 300_000, rules(1000, false, 0, 0)); // 5 minutes, 30 s each
        assertEquals(10, r.harvests());
        assertEquals(10, m.storage().get(Material.WHEAT));
        assertEquals(10, m.harvests());
        assertEquals(300_000, m.lastWorked());
    }

    @Test
    void halfAHarvestWaitsForTheRest() {
        Minion m = minion();
        assertEquals(1, advance(m, 45_000, rules(1000, false, 0, 0)).harvests());
        assertEquals(0.5, m.progress(), 1e-9);
        assertEquals(1, advance(m, 60_000, rules(1000, false, 0, 0)).harvests(), "the second half arrives");
        // Second by second (a loaded minion) gives the same as one long stretch.
        Minion slow = minion();
        int total = 0;
        for (long t = 1000; t <= 600_000; t += 1000) total += advance(slow, t, rules(1000, false, 0, 0)).harvests();
        assertEquals(20, total);
    }

    @Test
    void fertilizerCountsOnlyUntilItRunsOut() {
        Minion m = minion();
        m.fuel(100, 60_000); // twice as fast for the first minute
        assertEquals(6, advance(m, 120_000, rules(1000, false, 0, 0)).harvests()); // 4 fertilized + 2 normal
        assertEquals(0, m.fuelBonusAt(120_000));
    }

    @Test
    void aFullStorageStopsTheMinion() {
        Minion m = minion();
        Production.Result r = advance(m, 300_000, rules(5, false, 0, 0));
        assertEquals(5, r.harvests());
        assertEquals(Production.Status.FULL, r.status());
        assertEquals(0, m.progress(), "no progress piles up while full");
        assertEquals(0, advance(m, 600_000, rules(5, false, 0, 0)).harvests());
        // Emptied: it starts again from now, not from where it stopped.
        m.storage().clear();
        assertEquals(1, advance(m, 630_000, rules(5, false, 0, 0)).harvests());
    }

    @Test
    void autoSellEmptiesTheStorageWhenItFills() {
        Minion m = minion();
        Production.Result r = advance(m, 360_000, rules(5, true, 2, 0)); // 12 harvests
        assertEquals(12, r.harvests());
        assertEquals(10 * 2 * 0.5, r.sold(), 1e-9, "sold twice, 5 items each, at half of 2");
        assertEquals(10.0, m.earnings(), 1e-9);
        assertEquals(2, m.storage().total());
        assertEquals(Production.Status.WORKING, r.status());
    }

    @Test
    void itemsWithoutAPriceKeepItFullEvenWithAutoSell() {
        Minion m = minion();
        Production.Result r = advance(m, 300_000, rules(5, true, 0, 0));
        assertEquals(Production.Status.FULL, r.status());
        assertEquals(0, m.earnings());
    }

    @Test
    void timeAwayIsCapped() {
        Minion m = minion();
        Production.Result r = Production.advance(m, 3_600_000, true, rules(1000, false, 0, 60_000), new SplittableRandom(1));
        assertEquals(2, r.harvests(), "only the last minute of the hour counts");
        Minion watched = minion();
        assertEquals(120, Production.advance(watched, 3_600_000, false, rules(1000, false, 0, 60_000), new SplittableRandom(1)).harvests(),
                "the cap is for time away only");
    }

    @Test
    void noFieldNoHarvests() {
        Minion m = minion();
        m.spots(0);
        Production.Result r = advance(m, 300_000, rules(1000, false, 0, 0));
        assertEquals(0, r.harvests());
        assertEquals(Production.Status.NO_FIELD, r.status());
        Minion unknown = minion();
        unknown.spots(-1); // never looked at (its chunk never loaded since a restart): assumed fine
        assertEquals(10, advance(unknown, 300_000, rules(1000, false, 0, 0)).harvests());
    }

    @Test
    void dropsStayInTheirRange() {
        Drop seeds = new Drop(Material.WHEAT_SEEDS, 0, 2, 1);
        SplittableRandom rng = new SplittableRandom(7);
        boolean sawMin = false, sawMax = false;
        for (int i = 0; i < 500; i++) {
            int n = seeds.roll(rng);
            assertTrue(n >= 0 && n <= 2);
            sawMin |= n == 0;
            sawMax |= n == 2;
        }
        assertTrue(sawMin && sawMax);
        assertEquals(0, new Drop(Material.POISONOUS_POTATO, 1, 1, 0).roll(rng));
        assertEquals(1.0, seeds.average(), 1e-9);
        int rare = 0;
        Drop twoPercent = new Drop(Material.POISONOUS_POTATO, 1, 1, 0.02);
        for (int i = 0; i < 10_000; i++) rare += twoPercent.roll(rng);
        assertTrue(rare > 120 && rare < 280, "about 2%: " + rare);
    }

    @Test
    void sellAllTakesOnlyWhatHasAPrice() {
        Storage s = new Storage();
        s.add(Material.WHEAT, 10, 100);
        s.add(Material.DIRT, 3, 100);
        double money = Production.sellAll(s, item -> item == Material.WHEAT ? 1.5 : 0, 1);
        assertEquals(15, money, 1e-9);
        assertEquals(3, s.total());
        assertEquals(3, s.get(Material.DIRT));
    }

    @Test
    void autoBlockPacksNineIntoABlock() {
        Minion m = minion();
        advance(m, 900_000, crafting(ONE_WHEAT, 100, VANILLA)); // 30 harvests of 1 wheat
        assertEquals(3, m.storage().get(Material.HAY_BLOCK));
        assertEquals(3, m.storage().get(Material.WHEAT));
        assertEquals(6, m.storage().total(), "30 wheat take 6 places instead of 30");
    }

    @Test
    void autoSmeltCooksWhatHasAFurnaceRecipe() {
        Minion m = minion();
        List<Drop> potato = List.of(new Drop(Material.POTATO, 2, 2, 1), new Drop(Material.POISONOUS_POTATO, 1, 1, 1));
        advance(m, 300_000, crafting(potato, 1000, VANILLA.only(true, false)));
        assertEquals(20, m.storage().get(Material.BAKED_POTATO));
        assertEquals(0, m.storage().get(Material.POTATO));
        assertEquals(10, m.storage().get(Material.POISONOUS_POTATO), "no recipe: stays as it is");
    }

    @Test
    void smeltedItemsArePackedToo() {
        Recipes kelp = new Recipes(Map.of(Material.KELP, Material.DRIED_KELP),
                Map.of(Material.DRIED_KELP, new Recipes.Compact(Material.DRIED_KELP_BLOCK, 9)));
        Minion m = minion();
        advance(m, 270_000, crafting(List.of(new Drop(Material.KELP, 1, 1, 1)), 100, kelp)); // 9 harvests
        assertEquals(1, m.storage().get(Material.DRIED_KELP_BLOCK));
        assertEquals(1, m.storage().total());
    }

    @Test
    void packingWorksInAFullStorageAndNeverLosesWhatIsStored() {
        Storage s = new Storage();
        s.add(Material.WHEAT, 8, 10);
        s.add(Material.WHEAT_SEEDS, 2, 10);
        assertEquals(0, Production.store(s, Material.WHEAT, 1, 10, VANILLA), "the 9th wheat fits: the 8 become a block with it");
        assertEquals(1, s.get(Material.HAY_BLOCK));
        assertEquals(0, s.get(Material.WHEAT));
        assertEquals(3, s.total());
        Storage full = new Storage();
        full.add(Material.WHEAT, 3, 5);
        full.add(Material.WHEAT_SEEDS, 2, 5);
        assertEquals(2, Production.store(full, Material.WHEAT, 2, 5, VANILLA), "no room: the 2 new ones are lost...");
        assertEquals(3, full.get(Material.WHEAT), "...never the 3 already there");
        assertEquals(1, Production.store(full, Material.CARROT, 1, 5, VANILLA), "no recipe, no room");
    }

    @Test
    void switchingAnUpgradeOnProcessesWhatIsAlreadyStored() {
        Storage s = new Storage();
        s.add(Material.WHEAT, 20, 1000);
        s.add(Material.POTATO, 5, 1000);
        s.add(Material.CARROT, 4, 1000);
        Production.process(s, VANILLA);
        assertEquals(2, s.get(Material.HAY_BLOCK));
        assertEquals(2, s.get(Material.WHEAT));
        assertEquals(5, s.get(Material.BAKED_POTATO));
        assertEquals(4, s.get(Material.CARROT));
        assertEquals(13, s.total());
    }

    @Test
    void theItemFilterThrowsAwayWhatItShouldNotKeep() {
        List<Drop> wheat = List.of(new Drop(Material.WHEAT, 1, 1, 1), new Drop(Material.WHEAT_SEEDS, 2, 2, 1));
        Minion m = minion();
        Production.Result r = Production.advance(m, 300_000, false,
                new Production.Rules(30, 1000, wheat, false, 1, item -> 0, 0, Recipes.NONE, Set.of(Material.WHEAT_SEEDS)),
                new SplittableRandom(1));
        assertEquals(10, r.harvests());
        assertEquals(10, m.storage().get(Material.WHEAT));
        assertEquals(0, m.storage().get(Material.WHEAT_SEEDS), "never stored");
        assertEquals(0, r.lost(), "thrown away on purpose: not lost to a full storage");
    }
}
