package it.bamboo.minions.model;

import org.bukkit.Material;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.ToDoubleFunction;
import java.util.random.RandomGenerator;

/**
 * How much a minion farms in a stretch of time. Pure: the same rules apply every second while players are near and
 * in one go for the hours it was away, so being watched never changes the yield.
 * <p>
 * A harvest takes {@link Rules#seconds()} ({@code n}% less work while fertilized: {@code n}% more harvests per
 * second). What it harvests goes through the furnace and is packed into blocks if those upgrades are on
 * ({@link Rules#recipes()}). When the storage is full the minion stops, unless auto-sell sells it first; time spent
 * full is lost.
 */
public final class Production {

    public enum Status {WORKING, FULL, NO_FIELD}

    /**
     * @param seconds   between harvests, without fertilizer
     * @param capacity  items the storage holds
     * @param sellRate  share of the price auto-sell pays (0.9 = 90%)
     * @param price     unit price of an item (0 = can't be sold)
     * @param maxAwayMs most time farmed in one go when away; 0 = no limit
     * @param recipes   what auto-smelt and auto-block make of a harvest (only those that are on)
     * @param discarded drops its item filter throws away: never stored
     */
    public record Rules(double seconds, int capacity, List<Drop> drops, boolean autoSell, double sellRate,
                        ToDoubleFunction<Material> price, long maxAwayMs, Recipes recipes, Set<Material> discarded) {

        public Rules {
            recipes = recipes == null ? Recipes.NONE : recipes;
            discarded = discarded == null ? Set.of() : Set.copyOf(discarded);
        }
    }

    /** @param lost items that didn't fit in the storage; {@code sold} = money auto-sell added to the earnings */
    public record Result(int harvests, int lost, double sold, Status status) {
    }

    /** Most harvests in one call: a guard against configs like {@code seconds: 0.001} and very long absences. */
    static final int MAX_HARVESTS = 100_000;

    private Production() {
    }

    /**
     * Farms from the minion's {@code lastWorked} until {@code now}.
     *
     * @param away the minion wasn't loaded since {@code lastWorked}: {@link Rules#maxAwayMs()} applies
     */
    public static Result advance(Minion m, long now, boolean away, Rules rules, RandomGenerator rng) {
        long from = m.lastWorked();
        if (now <= from) return new Result(0, 0, 0, status(m, rules.capacity()));
        long elapsed = now - from;
        if (away && rules.maxAwayMs() > 0 && elapsed > rules.maxAwayMs()) {
            from = now - rules.maxAwayMs();
            elapsed = rules.maxAwayMs();
        }
        m.lastWorked(now);
        if (m.spots() == 0) return new Result(0, 0, 0, Status.NO_FIELD);

        double perMs = 1.0 / (Math.max(1, rules.seconds()) * 1000.0);
        long boosted = m.fuelBonus() > 0 && m.fuelUntil() > from ? Math.min(now, m.fuelUntil()) - from : 0;
        double progress = m.progress() + (elapsed - boosted) * perMs + boosted * perMs * (1 + m.fuelBonus() / 100.0);
        // The tolerance: thirty 1/30s added up can come to 0.999...; that harvest is due, not a second later.
        long due = (long) Math.floor(progress + 1e-9);
        progress = Math.max(0, progress - due);
        int n = (int) Math.min(due, MAX_HARVESTS);

        Storage storage = m.storage();
        int done = 0, lost = 0;
        double sold = 0;
        for (int i = 0; i < n; i++) {
            if (storage.total() >= rules.capacity()) {
                if (rules.autoSell()) sold += sellAll(storage, rules.price(), rules.sellRate());
                if (storage.total() >= rules.capacity()) break;
            }
            for (Drop d : rules.drops()) {
                if (rules.discarded().contains(d.item())) continue; // the item filter throws it away
                int k = d.roll(rng);
                if (k > 0) lost += store(storage, d.item(), k, rules.capacity(), rules.recipes());
            }
            done++;
        }
        // Auto-sell empties the storage the moment it fills, so a full minion is never seen with it on.
        if (rules.autoSell() && storage.total() >= rules.capacity()) sold += sellAll(storage, rules.price(), rules.sellRate());
        Status status = storage.total() >= rules.capacity() ? Status.FULL : Status.WORKING;
        m.progress(status == Status.FULL ? 0 : progress);
        m.addHarvests(done);
        m.addEarnings(sold);
        if (done > 0) m.markDirty();
        return new Result(done, lost, sold, status);
    }

    /**
     * Puts {@code amount} of a harvested item in the storage: smelted, then packed into blocks, as the recipes say.
     * Packing takes the loose items already there too, so 8 stored wheat and 1 more become a hay bale even in a full
     * storage. Items already stored are never lost.
     *
     * @return how many of the new items didn't fit
     */
    public static int store(Storage s, Material item, int amount, int capacity, Recipes recipes) {
        Material m = recipes.smelt().getOrDefault(item, item);
        Recipes.Compact c = recipes.blocks().get(m);
        if (c == null) return amount - s.add(m, amount, capacity);
        int loose = s.take(m, s.get(m)) + amount, made = loose / c.amount(), left = loose % c.amount();
        int madeIn = s.add(c.block(), made, capacity), leftIn = s.add(m, left, capacity);
        return (made - madeIn) * c.amount() + (left - leftIn);
    }

    /** Applies the recipes to everything already stored (an upgrade was just switched on). It never needs more room. */
    public static void process(Storage s, Recipes recipes) {
        for (var e : recipes.smelt().entrySet()) {
            int n = s.take(e.getKey(), s.get(e.getKey()));
            if (n > 0) s.add(e.getValue(), n, Integer.MAX_VALUE);
        }
        for (var e : recipes.blocks().entrySet()) {
            Recipes.Compact c = e.getValue();
            int made = s.get(e.getKey()) / c.amount();
            if (made <= 0) continue;
            s.take(e.getKey(), made * c.amount());
            s.add(c.block(), made, Integer.MAX_VALUE);
        }
    }

    public static Status status(Minion m, int capacity) {
        if (m.spots() == 0) return Status.NO_FIELD;
        return m.storage().total() >= capacity ? Status.FULL : Status.WORKING;
    }

    /**
     * Sells everything with a price, at {@code rate} of it.
     *
     * @return the money it made
     */
    public static double sellAll(Storage storage, ToDoubleFunction<Material> price, double rate) {
        double total = 0;
        for (Material item : new ArrayList<>(storage.contents().keySet())) {
            double p = price.applyAsDouble(item);
            if (!(p > 0) || !Double.isFinite(p)) continue;
            total += storage.take(item, storage.get(item)) * p * rate;
        }
        return total;
    }

    /** What selling everything would pay, without selling. */
    public static double worth(Storage storage, ToDoubleFunction<Material> price, double rate) {
        double total = 0;
        for (var e : storage.contents().entrySet()) {
            double p = price.applyAsDouble(e.getKey());
            if (p > 0 && Double.isFinite(p)) total += e.getValue() * p * rate;
        }
        return total;
    }
}
