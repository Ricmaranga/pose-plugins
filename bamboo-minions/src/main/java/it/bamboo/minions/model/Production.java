package it.bamboo.minions.model;

import org.bukkit.Material;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToDoubleFunction;
import java.util.random.RandomGenerator;

/**
 * How much a minion farms in a stretch of time. Pure: the same rules apply every second while players are near and
 * in one go for the hours it was away, so being watched never changes the yield.
 * <p>
 * A harvest takes {@link Rules#seconds()} ({@code n}% less work while fertilized: {@code n}% more harvests per
 * second). When the storage is full the minion stops, unless auto-sell sells it first; time spent full is lost.
 */
public final class Production {

    public enum Status {WORKING, FULL, NO_FIELD}

    /**
     * @param seconds   between harvests, without fertilizer
     * @param capacity  items the storage holds
     * @param sellRate  share of the price auto-sell pays (0.9 = 90%)
     * @param price     unit price of an item (0 = can't be sold)
     * @param maxAwayMs most time farmed in one go when away; 0 = no limit
     */
    public record Rules(double seconds, int capacity, List<Drop> drops, boolean autoSell, double sellRate,
                        ToDoubleFunction<Material> price, long maxAwayMs) {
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
                int k = d.roll(rng);
                if (k > 0) lost += k - storage.add(d.item(), k, rules.capacity());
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
