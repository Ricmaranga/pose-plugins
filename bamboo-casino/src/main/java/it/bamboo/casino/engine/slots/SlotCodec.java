package it.bamboo.casino.engine.slots;

import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * Reads the game part of a machine from {@code slots.yml}. Needs only the YAML classes, so it runs in unit tests.
 * <pre>
 * reels: 3
 * lines: [[1,1,1], [0,0,0]]       # row (0 top, 1 middle, 2 bottom) on each reel
 * symbols:
 *   cherry:
 *     material: SWEET_BERRIES
 *     name: "&cCherry"
 *     weight: 30                   # or one per reel: [30, 30, 25]
 *     pays: {1: 0.2, 2: 0.6, 3: 3}
 *     wild: false
 *     scatter: false
 * jackpot:
 *   symbol: seven
 *   count: 3
 *   seed: 10000
 *   contribution: 0.02
 * </pre>
 */
public final class SlotCodec {

    private SlotCodec() {
    }

    /** @throws IllegalArgumentException with a readable reason */
    public static SlotMachine parse(String id, ConfigurationSection s) {
        int reels = s.getInt("reels", 3);
        List<int[]> lines = new ArrayList<>();
        for (Object o : s.getList("lines", List.of())) {
            if (!(o instanceof List<?> list)) throw new IllegalArgumentException("each line must be a list like [1, 1, 1]");
            int[] line = new int[list.size()];
            for (int i = 0; i < list.size(); i++) line[i] = toInt(list.get(i), "line rows");
            lines.add(line);
        }
        if (lines.isEmpty()) {
            int[] middle = new int[reels];
            java.util.Arrays.fill(middle, 1);
            lines.add(middle);
        }

        ConfigurationSection syms = s.getConfigurationSection("symbols");
        if (syms == null) throw new IllegalArgumentException("'symbols' is missing");
        List<SlotSymbol> symbols = new ArrayList<>();
        List<String> ids = new ArrayList<>();
        for (String key : syms.getKeys(false)) {
            ConfigurationSection y = syms.getConfigurationSection(key);
            if (y == null) continue;
            symbols.add(symbol(key, y, reels));
            ids.add(key.toLowerCase(Locale.ROOT));
        }

        SlotMachine.Jackpot jackpot = null;
        ConfigurationSection jp = s.getConfigurationSection("jackpot");
        if (jp != null && jp.getBoolean("enabled", true)) {
            String sym = jp.getString("symbol", "").toLowerCase(Locale.ROOT);
            int idx = ids.indexOf(sym);
            if (idx < 0) throw new IllegalArgumentException("jackpot symbol '" + sym + "' is not one of the symbols");
            jackpot = new SlotMachine.Jackpot(idx, Math.max(1, jp.getInt("count", reels)),
                    Math.max(0, jp.getDouble("seed", 0)), Math.max(0, Math.min(0.5, jp.getDouble("contribution", 0.01))));
        }
        return new SlotMachine(id, reels, lines, symbols, jackpot);
    }

    private static SlotSymbol symbol(String key, ConfigurationSection y, int reels) {
        int[] weights = new int[reels];
        if (y.isList("weight")) {
            List<?> list = y.getList("weight", List.of());
            if (list.size() != reels) throw new IllegalArgumentException("symbol " + key + ": 'weight' needs " + reels + " numbers (one per reel)");
            for (int i = 0; i < reels; i++) weights[i] = toInt(list.get(i), "symbol " + key + " weight");
        } else {
            java.util.Arrays.fill(weights, y.getInt("weight", 10));
        }
        Map<Integer, Double> pays = new TreeMap<>();
        ConfigurationSection p = y.getConfigurationSection("pays");
        if (p != null) {
            for (String count : p.getKeys(false)) {
                int n;
                try {
                    n = Integer.parseInt(count.trim());
                } catch (NumberFormatException e) {
                    throw new IllegalArgumentException("symbol " + key + ": pays keys must be counts like 3");
                }
                double m = p.getDouble(count);
                if (n > 0 && m > 0) pays.put(n, m);
            }
        }
        return new SlotSymbol(key.toLowerCase(Locale.ROOT), y.getString("material", "STONE"), y.getString("name", key),
                weights, new TreeMap<>(pays), y.getBoolean("wild", false), y.getBoolean("scatter", false),
                y.getInt("custom-model-data", 0));
    }

    private static int toInt(Object o, String what) {
        if (o instanceof Number n) return n.intValue();
        try {
            return Integer.parseInt(String.valueOf(o).trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(what + " must be whole numbers");
        }
    }
}
