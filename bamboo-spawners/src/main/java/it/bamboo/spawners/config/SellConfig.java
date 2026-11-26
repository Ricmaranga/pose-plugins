package it.bamboo.spawners.config;

import it.bamboo.core.BambooCore;
import it.bamboo.core.config.YamlFile;
import it.bamboo.core.economy.Worth;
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
 * <p>
 * Prices can also come from EssentialsX's {@code worth.yml} ({@link Source}), so {@code /sell} and spawner storage
 * pay the same for every item.
 */
public final class SellConfig {

    /** Where unit prices come from. */
    public enum Source {
        /** worth.yml when it lists the item, otherwise the {@code prices} list. */
        BOTH,
        /** Only EssentialsX's worth.yml. */
        ESSENTIALS,
        /** Only the {@code prices} list in prices.yml. */
        BBSPAWNERS
    }

    private final JavaPlugin plugin;
    // Settings file: new options are added, but price and multiplier entries the admin deleted stay deleted.
    private final YamlFile file;
    /** bbCore's reader of EssentialsX's worth.yml, shared with every Bamboo plugin that sells. */
    private final Worth worth;
    private final Map<Material, Double> prices = new EnumMap<>(Material.class);
    private final Map<String, Double> multipliers = new LinkedHashMap<>();
    private boolean enabled = true;
    private String currency = "vault";
    private Source source = Source.BOTH;

    public SellConfig(JavaPlugin plugin) {
        this.plugin = plugin;
        this.file = new YamlFile(plugin, "prices.yml", true, "prices", "multipliers");
        this.worth = BambooCore.get().worth();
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
        String src = y.getString("source", "both").trim().toUpperCase(Locale.ROOT);
        try {
            source = Source.valueOf(src);
        } catch (IllegalArgumentException e) {
            plugin.getLogger().warning("prices.yml: unknown source '" + src + "' (use both, essentials or bbspawners); using both.");
            source = Source.BOTH;
        }
        if (usesEssentials()) {
            worth.loadNow();
            if (worth.exists()) {
                plugin.getLogger().info("Sell prices: " + worth.size() + " items from EssentialsX worth.yml"
                        + (source == Source.BOTH ? ", the rest from prices.yml." : "."));
            } else if (source == Source.ESSENTIALS) {
                plugin.getLogger().warning("prices.yml: source is 'essentials' but " + worth.file().getPath()
                        + " doesn't exist, so nothing can be sold.");
            }
        }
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

    public Source source() {
        return source;
    }

    public boolean usesEssentials() {
        return source != Source.BBSPAWNERS;
    }

    public Worth worth() {
        return worth;
    }

    /** Unit price, 0 if the item can't be sold. */
    public double price(Material material) {
        return switch (source) {
            case BBSPAWNERS -> prices.getOrDefault(material, 0.0);
            case ESSENTIALS -> {
                Double p = worth.price(material);
                yield p == null ? 0.0 : p;
            }
            case BOTH -> {
                Double p = worth.price(material);
                yield p != null ? p : prices.getOrDefault(material, 0.0);
            }
        };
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
