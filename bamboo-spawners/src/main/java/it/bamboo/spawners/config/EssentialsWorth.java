package it.bamboo.spawners.config;

import it.bamboo.core.plugin.PluginFolders;
import it.bamboo.core.scheduler.Tasks;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Level;

/**
 * Sell prices from EssentialsX's {@code worth.yml}, so {@code /sell} and spawner storage pay the same.
 * <p>
 * Read straight from the file (no EssentialsX API, any load order). EssentialsX writes it on {@code /setworth},
 * so the file is checked every few seconds and re-read in the background when it changes.
 */
public final class EssentialsWorth {

    private final JavaPlugin plugin;
    private final File file;
    private volatile Map<Material, Double> prices = Map.of();
    private long seenModified = -1;
    private long seenLength = -1;
    private boolean loading;

    public EssentialsWorth(JavaPlugin plugin) {
        this.plugin = plugin;
        // Essentials' folder is next to the jars, not next to ours (that is inside plugins/bbPlugins).
        this.file = new File(PluginFolders.serverPluginsFolder(plugin), "Essentials" + File.separator + "worth.yml");
    }

    public File file() {
        return file;
    }

    public boolean exists() {
        return file.isFile();
    }

    /** Unit price, or null if worth.yml doesn't list the item. */
    public Double price(Material material) {
        return prices.get(material);
    }

    public int size() {
        return prices.size();
    }

    /** Reads the file now, on the calling thread (startup and reloads). */
    public void loadNow() {
        seenModified = file.lastModified();
        seenLength = file.length();
        Map<Material, Double> read = read();
        prices = read == null ? Map.of() : read;
    }

    /**
     * Main thread, every few seconds: if the file changed, re-reads it in the background and then runs
     * {@code onChanged} on the main thread.
     */
    public void checkForChanges(Tasks tasks, Runnable onChanged) {
        if (loading) return;
        long modified = file.lastModified();
        long length = file.length();
        if (modified == seenModified && length == seenLength) return;
        seenModified = modified;
        seenLength = length;
        loading = true;
        tasks.async(() -> {
            Map<Material, Double> read = read();
            tasks.sync(() -> {
                loading = false;
                if (read == null) return; // YAML error (or a half-written file): keep the old prices
                prices = read;
                plugin.getLogger().info("Reloaded " + read.size() + " sell prices from EssentialsX worth.yml.");
                onChanged.run();
            });
        });
    }

    /** @return the prices, or null if the file exists but can't be parsed */
    private Map<Material, Double> read() {
        if (!file.isFile()) return Map.of();
        YamlConfiguration y = new YamlConfiguration();
        try {
            y.load(file);
        } catch (Exception e) {
            plugin.getLogger().log(Level.WARNING, "EssentialsX worth.yml has a YAML error; keeping the previous sell prices.", e);
            return null;
        }
        return parse(y);
    }

    /**
     * EssentialsX's format: {@code worth.<item>: <price>}, where the item name is lower case without underscores
     * ({@code rottenflesh}) and old files may nest it per data value ({@code wool: {'0': 2}} or {@code '*'}).
     * Names with underscores or upper case are accepted too.
     */
    static Map<Material, Double> parse(YamlConfiguration y) {
        ConfigurationSection worth = y.getConfigurationSection("worth");
        if (worth == null) return Map.of();
        Map<String, Double> byName = new HashMap<>();
        for (String key : worth.getKeys(false)) {
            double price;
            if (worth.isConfigurationSection(key)) {
                ConfigurationSection s = worth.getConfigurationSection(key);
                price = s.contains("0") ? s.getDouble("0") : s.getDouble("*", 0);
            } else {
                price = worth.getDouble(key, 0);
            }
            if (price > 0 && Double.isFinite(price)) byName.put(normalize(key), price);
        }
        Map<Material, Double> out = new EnumMap<>(Material.class);
        if (byName.isEmpty()) return out;
        for (Material m : Material.values()) {
            if (m.name().startsWith("LEGACY_")) continue;
            Double p = byName.get(normalize(m.name()));
            if (p != null) out.put(m, p);
        }
        return Collections.unmodifiableMap(out);
    }

    static String normalize(String name) {
        return name.toLowerCase(Locale.ROOT).replace("_", "").replace(" ", "").replace("-", "");
    }
}
