package it.bamboo.casino.engine.slots;

import java.util.Collections;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;

/**
 * A reel symbol.
 *
 * @param material  item shown in the menu (a material name or {@code head-<base64>}, resolved by the menu)
 * @param weights   chance weight on each reel (same length as the machine's reels)
 * @param pays      count → multiplier of the total bet. For line symbols the count is consecutive from the left;
 *                  for the scatter it is the number anywhere on screen. A count without its own entry uses the
 *                  highest entry below it, so {@code {1: 1}} means "one or more".
 */
public record SlotSymbol(String id, String material, String name, int[] weights, NavigableMap<Integer, Double> pays,
                         boolean wild, boolean scatter, int customModelData) {

    public SlotSymbol {
        pays = Collections.unmodifiableNavigableMap(new TreeMap<>(pays == null ? Map.of() : pays));
        weights = weights.clone();
    }

    /** Multiplier for {@code count} matching symbols, 0 if that count doesn't pay. */
    public double pay(int count) {
        Map.Entry<Integer, Double> e = pays.floorEntry(count);
        return e == null ? 0 : e.getValue();
    }

    public int minPayingCount() {
        return pays.isEmpty() ? Integer.MAX_VALUE : pays.firstKey();
    }
}
