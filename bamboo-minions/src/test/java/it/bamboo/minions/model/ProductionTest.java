package it.bamboo.minions.model;

import it.bamboo.core.util.BlockPos;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;

import java.util.List;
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
        return new Production.Rules(30, capacity, ONE_WHEAT, autoSell, 0.5, item -> price, maxAwayMs);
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
}
