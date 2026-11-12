package it.bamboo.spawners.model;

import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Shop discounts for buying several spawners at once: "5 or more: 5% off, 16 or more: 10% off".
 * The best tier reached applies to the whole purchase. Immutable; tiers are sorted by quantity, one per quantity.
 * <p>
 * YAML: {@code bulk-discounts: [{min: 5, percent: 5}, {min: 16, percent: 10}]}, at the top of shop.yml for every
 * entry, or inside an entry to replace the shop's list for it ({@code []} = no discount for that entry).
 */
public final class BulkDiscounts {

    /** {@code percent} off for buying at least {@code min} spawners. */
    public record Tier(int min, double percent) {
        public Tier {
            min = Math.max(MIN_QUANTITY, min);
            percent = Double.isFinite(percent) ? Math.max(0, Math.min(100, percent)) : 0;
        }
    }

    /** A discount is for buying more than one. */
    public static final int MIN_QUANTITY = 2;
    public static final BulkDiscounts NONE = new BulkDiscounts(List.of());

    private final List<Tier> tiers;

    public BulkDiscounts(Collection<Tier> tiers) {
        // One tier per quantity; a later duplicate replaces the earlier one.
        Map<Integer, Tier> byMin = new TreeMap<>();
        for (Tier t : tiers) byMin.put(t.min(), t);
        this.tiers = List.copyOf(byMin.values());
    }

    public List<Tier> tiers() {
        return tiers;
    }

    public boolean isEmpty() {
        return tiers.isEmpty();
    }

    /** The best tier this quantity reaches, or null if none. */
    public Tier forQuantity(int quantity) {
        Tier best = null;
        for (Tier t : tiers) {
            if (t.min() <= quantity && t.percent() > 0 && (best == null || t.percent() > best.percent())) best = t;
        }
        return best;
    }

    /** The first tier above this quantity that gives a bigger discount, or null (for "buy 16+ to get 10% off"). */
    public Tier next(int quantity) {
        Tier current = forQuantity(quantity);
        double have = current == null ? 0 : current.percent();
        for (Tier t : tiers) {
            if (t.min() > quantity && t.percent() > have) return t;
        }
        return null;
    }

    /** What the full price is multiplied by: {@code 0.9} for 10% off, {@code 1} without a discount. */
    public double factor(int quantity) {
        Tier t = forQuantity(quantity);
        return t == null ? 1 : 1 - t.percent() / 100.0;
    }

    /** Copy with {@code tier} added, replacing a tier for the same quantity. */
    public BulkDiscounts with(Tier tier) {
        List<Tier> list = new ArrayList<>(tiers);
        list.removeIf(t -> t.min() == tier.min());
        list.add(tier);
        return new BulkDiscounts(list);
    }

    public BulkDiscounts without(int min) {
        List<Tier> list = new ArrayList<>(tiers);
        list.removeIf(t -> t.min() == min);
        return new BulkDiscounts(list);
    }

    /** Copy with one tier's quantity changed (its percent is kept). */
    public BulkDiscounts moved(int oldMin, int newMin) {
        Tier old = tiers.stream().filter(t -> t.min() == oldMin).findFirst().orElse(null);
        if (old == null) return this;
        return without(oldMin).with(new Tier(newMin, old.percent()));
    }

    // ------------------------------------------------------------------ YAML

    /** The list under {@code key}, or null if the key is missing (an entry then uses the shop's list). */
    public static BulkDiscounts load(ConfigurationSection parent, String key) {
        if (parent == null || !parent.contains(key, true)) return null;
        List<Tier> list = new ArrayList<>();
        for (Map<?, ?> m : parent.getMapList(key)) {
            Object min = m.get("min");
            Object percent = m.get("percent");
            if (min instanceof Number n && percent instanceof Number p) list.add(new Tier(n.intValue(), p.doubleValue()));
        }
        return new BulkDiscounts(list);
    }

    public void save(ConfigurationSection parent, String key) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Tier t : tiers) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("min", t.min());
            m.put("percent", t.percent() == Math.rint(t.percent()) ? (Object) (int) t.percent() : t.percent());
            out.add(m);
        }
        parent.set(key, out);
    }

    /** {@code 12.5 -> "12.5"}, {@code 10.0 -> "10"}. */
    public static String percentText(double percent) {
        return percent == Math.rint(percent) ? Long.toString((long) percent) : String.valueOf(Math.round(percent * 100) / 100.0);
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof BulkDiscounts other && other.tiers.equals(tiers);
    }

    @Override
    public int hashCode() {
        return tiers.hashCode();
    }

    @Override
    public String toString() {
        return tiers.toString();
    }
}
