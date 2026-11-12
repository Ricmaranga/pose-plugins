package it.bamboo.core.economy;

import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * An immutable list of {@link Cost}s, all of which must be paid. An empty list means "free".
 * <p>
 * Config formats accepted by {@link #fromConfig(Object)}, so admins can write whatever is most natural:
 * <pre>
 * costs:                      # list form (recommended: ordered, allows any currency)
 *   - currency: vault
 *     amount: 5000
 *   - currency: exp_levels
 *     amount: 10
 * costs:                      # map form
 *   vault: 5000
 *   item:diamond: 3
 * costs: 5000                 # shorthand: Vault money
 * costs: []                   # free
 * </pre>
 */
public final class Price {

    public static final Price FREE = new Price(List.of());

    private final List<Cost> costs;

    private Price(List<Cost> costs) {
        this.costs = costs;
    }

    public static Price of(List<Cost> costs) {
        if (costs == null || costs.isEmpty()) return FREE;
        List<Cost> clean = new ArrayList<>();
        for (Cost c : costs) if (c != null && c.amount() > 0) clean.add(c);
        return clean.isEmpty() ? FREE : new Price(Collections.unmodifiableList(clean));
    }

    public static Price of(Cost... costs) {
        return of(List.of(costs));
    }

    public List<Cost> costs() {
        return costs;
    }

    public boolean isFree() {
        return costs.isEmpty();
    }

    /** Every amount multiplied (e.g. by a spawner stack size). */
    public Price multiply(double factor) {
        if (isFree() || factor == 1) return this;
        List<Cost> out = new ArrayList<>(costs.size());
        for (Cost c : costs) out.add(c.times(factor));
        return of(out);
    }

    /** Copy with {@code cost} replacing any existing cost in the same currency (or appended). */
    public Price with(Cost cost) {
        List<Cost> out = new ArrayList<>(costs.size() + 1);
        boolean replaced = false;
        for (Cost c : costs) {
            if (c.currency().equals(cost.currency())) {
                if (!replaced) out.add(cost);
                replaced = true;
            } else {
                out.add(c);
            }
        }
        if (!replaced) out.add(cost);
        return of(out);
    }

    public Price without(String currency) {
        List<Cost> out = new ArrayList<>(costs);
        out.removeIf(c -> c.currency().equalsIgnoreCase(currency));
        return of(out);
    }

    /** Sums amounts per currency (a price may list the same currency twice). */
    public Map<String, Double> totals() {
        Map<String, Double> map = new LinkedHashMap<>();
        for (Cost c : costs) map.put(c.currency(), map.getOrDefault(c.currency(), 0.0) + c.amount());
        return map;
    }

    // ---------------------------------------------------------------- config

    /** Parses the value found at a config path. Never throws; unknown shapes yield {@link #FREE}. */
    public static Price fromConfig(Object raw) {
        if (raw == null) return FREE;
        List<Cost> out = new ArrayList<>();
        if (raw instanceof Number n) {
            out.add(new Cost("vault", n.doubleValue()));
        } else if (raw instanceof ConfigurationSection section) {
            for (String key : section.getKeys(false)) {
                out.add(new Cost(key, section.getDouble(key)));
            }
        } else if (raw instanceof Map<?, ?> map) {
            addFromMap(map, out);
        } else if (raw instanceof List<?> list) {
            for (Object o : list) {
                if (o instanceof Map<?, ?> m) {
                    addFromMap(m, out);
                } else if (o instanceof ConfigurationSection s) {
                    String cur = s.getString("currency");
                    if (cur != null) out.add(new Cost(cur, s.getDouble("amount")));
                }
            }
        }
        return of(out);
    }

    private static void addFromMap(Map<?, ?> map, List<Cost> out) {
        Object cur = map.get("currency");
        Object amt = map.get("amount");
        if (cur != null) {
            // list entry: {currency: vault, amount: 5000}
            out.add(new Cost(String.valueOf(cur), toDouble(amt)));
            return;
        }
        // map form: {vault: 5000, exp_levels: 10}
        for (Map.Entry<?, ?> e : map.entrySet()) {
            out.add(new Cost(String.valueOf(e.getKey()), toDouble(e.getValue())));
        }
    }

    private static double toDouble(Object o) {
        if (o instanceof Number n) return n.doubleValue();
        if (o == null) return 0;
        try {
            return Double.parseDouble(String.valueOf(o).trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** List form for saving with {@code section.set(path, price.toConfig())}. Whole amounts are written as integers. */
    public List<Map<String, Object>> toConfig() {
        List<Map<String, Object>> list = new ArrayList<>();
        for (Cost c : costs) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("currency", c.currency());
            double a = c.amount();
            if (a == Math.rint(a) && Math.abs(a) < 9e15) m.put("amount", (long) a);
            else m.put("amount", a);
            list.add(m);
        }
        return list;
    }

    // ---------------------------------------------------------------- display

    /** One formatted line per cost, e.g. {@code ["$5,000", "10 Levels"]}; unknown currencies are shown with their id. */
    public List<String> describe(CurrencyRegistry registry) {
        List<String> lines = new ArrayList<>(costs.size());
        for (Map.Entry<String, Double> e : totals().entrySet()) {
            Currency c = registry.get(e.getKey());
            lines.add(c == null ? e.getValue() + " " + e.getKey() + " (unknown currency)" : c.format(c.normalize(e.getValue())));
        }
        return lines;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof Price p && p.costs.equals(costs);
    }

    @Override
    public int hashCode() {
        return costs.hashCode();
    }

    @Override
    public String toString() {
        return "Price" + costs;
    }
}
