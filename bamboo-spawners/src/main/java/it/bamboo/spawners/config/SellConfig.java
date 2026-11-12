package it.bamboo.spawners.config;

import it.bamboo.core.config.YamlFile;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * {@code prices.yml}: sell prices for virtual-storage loot, the currency they are paid in, and
 * permission-based multipliers ({@code bbspawners.sell.multiplier.<name>}).
 */
public final class SellConfig {

    private final JavaPlugin plugin;
    private final YamlFile file;
    private final Map<Material, Double> prices = new EnumMap<>(Material.class);
    private final Map<String, Double> multipliers = new LinkedHashMap<>();
    private boolean enabled = true;
    private String currency = "vault";

    public SellConfig(JavaPlugin plugin) {
        this.plugin = plugin;
        this.file = new YamlFile(plugin, "prices.yml", false);
        parse();
    }

    public void reload() {
        file.reload();
        parse();
    }

    private void parse() {
        YamlConfiguration y = file.get();
        prices.clear();
        multipliers.clear();
        enabled = y.getBoolean("enabled", true);
        currency = y.getString("currency", "vault");
        ConfigurationSection ps = y.getConfigurationSection("prices");
        if (ps != null) {
            for (String key : ps.getKeys(false)) {
                Material m = Material.matchMaterial(key);
                if (m == null) {
                    plugin.getLogger().warning("prices.yml: unknown material '" + key + "'; skipped.");
                    continue;
                }
                double p = ps.getDouble(key, 0);
                if (p > 0) prices.put(m, p);
            }
        }
        ConfigurationSection ms = y.getConfigurationSection("multipliers");
        if (ms != null) {
            for (String key : ms.getKeys(false)) {
                double v = ms.getDouble(key, 1);
                if (v > 0) multipliers.put(key.toLowerCase(Locale.ROOT), v);
            }
        }
    }

    public boolean enabled() {
        return enabled;
    }

    public String currency() {
        return currency;
    }

    /** Unit price, 0 if the item can't be sold. */
    public double price(Material material) {
        return prices.getOrDefault(material, 0.0);
    }

    /** Highest multiplier the player has permission for (1.0 if none). */
    public double multiplier(Player player) {
        double best = 1.0;
        for (Map.Entry<String, Double> e : multipliers.entrySet()) {
            if (player.hasPermission("bbspawners.sell.multiplier." + e.getKey())) best = Math.max(best, e.getValue());
        }
        return best;
    }
}
