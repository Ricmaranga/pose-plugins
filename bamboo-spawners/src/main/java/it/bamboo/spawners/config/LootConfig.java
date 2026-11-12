package it.bamboo.spawners.config;

import it.bamboo.core.config.YamlFile;
import it.bamboo.spawners.model.LootTable;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.EntityType;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * {@code loot.yml}: what each mob produces in virtual-storage mode.
 * <pre>
 * ZOMBIE:
 *   xp: 5            # or "1-3"
 *   drops:
 *     - material: ROTTEN_FLESH
 *       amount: 0-2  # or min/max keys
 *       chance: 100  # percent per mob
 * </pre>
 * Mobs not listed use the {@code default} table.
 */
public final class LootConfig {

    private final JavaPlugin plugin;
    private final YamlFile file;
    private final Map<EntityType, LootTable> tables = new EnumMap<>(EntityType.class);
    private LootTable fallback = LootTable.EMPTY;

    public LootConfig(JavaPlugin plugin) {
        this.plugin = plugin;
        this.file = new YamlFile(plugin, "loot.yml", false);
        parse();
    }

    public void reload() {
        file.reload();
        parse();
    }

    private void parse() {
        YamlConfiguration y = file.get();
        tables.clear();
        fallback = LootTable.EMPTY;
        for (String key : y.getKeys(false)) {
            ConfigurationSection s = y.getConfigurationSection(key);
            if (s == null) continue;
            LootTable table = parseTable(key, s);
            if (key.equalsIgnoreCase("default")) {
                fallback = table;
                continue;
            }
            try {
                tables.put(EntityType.valueOf(key.trim().toUpperCase(Locale.ROOT)), table);
            } catch (IllegalArgumentException e) {
                plugin.getLogger().warning("loot.yml: unknown entity '" + key + "'; skipped.");
            }
        }
    }

    private LootTable parseTable(String key, ConfigurationSection s) {
        int[] xp = range(s.getString("xp", "0"), 0);
        List<LootTable.Drop> drops = new ArrayList<>();
        for (Map<?, ?> m : s.getMapList("drops")) {
            Object matObj = m.get("material");
            Material mat = matObj == null ? null : Material.matchMaterial(String.valueOf(matObj));
            if (mat == null || !mat.isItem() || mat.isAir()) {
                plugin.getLogger().warning("loot.yml " + key + ": invalid material '" + matObj + "'; drop skipped.");
                continue;
            }
            int min;
            int max;
            if (m.containsKey("amount")) {
                int[] r = range(String.valueOf(m.get("amount")), 1);
                min = r[0];
                max = r[1];
            } else {
                min = toInt(m.get("min"), 1);
                max = toInt(m.get("max"), min);
            }
            double chance = m.containsKey("chance") ? toDouble(m.get("chance"), 100) : 100;
            drops.add(new LootTable.Drop(mat, min, max, chance));
        }
        return new LootTable(xp[0], xp[1], drops);
    }

    /** Parses {@code "5"} or {@code "1-3"} into {min, max}. */
    static int[] range(String text, int def) {
        if (text == null) return new int[]{def, def};
        String t = text.trim();
        int dash = t.indexOf('-', 1);
        try {
            if (dash > 0) {
                int a = Integer.parseInt(t.substring(0, dash).trim());
                int b = Integer.parseInt(t.substring(dash + 1).trim());
                return new int[]{Math.min(a, b), Math.max(a, b)};
            }
            int v = Integer.parseInt(t);
            return new int[]{v, v};
        } catch (NumberFormatException e) {
            return new int[]{def, def};
        }
    }

    private static int toInt(Object o, int def) {
        if (o instanceof Number n) return n.intValue();
        try {
            return o == null ? def : Integer.parseInt(String.valueOf(o).trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private static double toDouble(Object o, double def) {
        if (o instanceof Number n) return n.doubleValue();
        try {
            return o == null ? def : Double.parseDouble(String.valueOf(o).trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    public LootTable table(EntityType type) {
        return tables.getOrDefault(type, fallback);
    }
}
