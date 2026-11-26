package it.bamboo.minions.model;

import org.bukkit.Material;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** What a minion has harvested: a count per item, in the order the items first arrived. */
public final class Storage {

    private final Map<Material, Integer> items = new LinkedHashMap<>();
    private int total;

    public int total() {
        return total;
    }

    public boolean isEmpty() {
        return total == 0;
    }

    public int get(Material item) {
        return items.getOrDefault(item, 0);
    }

    public Map<Material, Integer> contents() {
        return Collections.unmodifiableMap(items);
    }

    /** Adds as many as fit under {@code capacity}; @return how many were added */
    public int add(Material item, int amount, int capacity) {
        int n = Math.min(Math.max(0, amount), Math.max(0, capacity - total));
        if (n > 0) {
            items.merge(item, n, Integer::sum);
            total += n;
        }
        return n;
    }

    /** @return how many were taken (at most what is there) */
    public int take(Material item, int amount) {
        int have = get(item), n = Math.min(have, Math.max(0, amount));
        if (n <= 0) return 0;
        if (n == have) items.remove(item);
        else items.put(item, have - n);
        total -= n;
        return n;
    }

    public void clear() {
        items.clear();
        total = 0;
    }

    /** {@code "WHEAT:120,WHEAT_SEEDS:30"}, for the database. */
    public String encode() {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<Material, Integer> e : items.entrySet()) {
            if (!sb.isEmpty()) sb.append(',');
            sb.append(e.getKey().name()).append(':').append(e.getValue());
        }
        return sb.toString();
    }

    /** Reads {@link #encode()}'s text; unknown items and bad numbers are skipped. */
    public static Storage decode(String text) {
        Storage s = new Storage();
        if (text == null || text.isBlank()) return s;
        for (String part : text.split(",")) {
            int colon = part.lastIndexOf(':');
            if (colon <= 0) continue;
            Material m = Material.matchMaterial(part.substring(0, colon).trim());
            if (Materials.isAir(m)) continue;
            try {
                int n = Integer.parseInt(part.substring(colon + 1).trim());
                if (n > 0) s.add(m, n, Integer.MAX_VALUE);
            } catch (NumberFormatException ignored) {
                // damaged entry: skip it, keep the rest
            }
        }
        return s;
    }
}
