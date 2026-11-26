package it.bamboo.core.economy;

import it.bamboo.core.plugin.PluginFolders;
import it.bamboo.core.scheduler.Tasks;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Level;

/**
 * Sell prices from EssentialsX's {@code worth.yml}, for every Bamboo plugin that sells items (bbSpawners, bbMinions),
 * so they pay what {@code /sell} pays.
 * <p>
 * Read straight from the file (no EssentialsX API, any load order). EssentialsX writes it on {@code /setworth}, so
 * the file is checked every 5 seconds and re-read in the background when it changes; plugins hear about it through
 * {@link #onChange}. A YAML error (or a half-written file) keeps the previous prices.
 */
public final class Worth {

    private static final long CHECK_TICKS = 100L;

    private final JavaPlugin core;
    private final File file;
    private final List<Map.Entry<Plugin, Runnable>> listeners = new CopyOnWriteArrayList<>();
    private volatile Map<Material, Double> prices = Map.of();
    private long seenModified = -1;
    private long seenLength = -1;
    private boolean loading;
    private BukkitTask check;

    public Worth(JavaPlugin core) {
        this.core = core;
        // Essentials' folder is next to the jars, not next to ours (that is inside plugins/bbPlugins).
        this.file = new File(PluginFolders.serverPluginsFolder(core), "Essentials" + File.separator + "worth.yml");
    }

    public File file() {
        return file;
    }

    /** Whether worth.yml is there (EssentialsX installed). */
    public boolean exists() {
        return file.isFile();
    }

    /** Unit price, or null if worth.yml doesn't list the item (or there is no worth.yml). */
    public Double price(Material material) {
        return material == null ? null : prices.get(material);
    }

    /** Items worth.yml has a price for. */
    public int size() {
        return prices.size();
    }

    /** Reads the file now, on the calling thread (startup and reloads). */
    public void loadNow() {
        seenModified = file.lastModified();
        seenLength = file.length();
        Map<Material, Double> read = read();
        if (read != null) prices = read;
    }

    /** From now on, checks the file every 5 seconds (bbCore's enable). */
    public void start(Tasks tasks) {
        stop();
        check = tasks.timer(() -> checkForChanges(tasks), CHECK_TICKS, CHECK_TICKS);
    }

    public void stop() {
        if (check != null) check.cancel();
        check = null;
    }

    /**
     * Runs {@code onChanged} on the main thread every time worth.yml's prices change outside a reload (a
     * {@code /setworth}), while {@code plugin} is enabled: to refresh what shows prices.
     */
    public void onChange(Plugin plugin, Runnable onChanged) {
        listeners.add(Map.entry(plugin, onChanged));
    }

    /** Main thread: if the file changed, re-reads it in the background, then tells the plugins on the main thread. */
    private void checkForChanges(Tasks tasks) {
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
                if (read == null) return;
                prices = read;
                core.getLogger().info("Reloaded " + read.size() + " sell prices from EssentialsX worth.yml.");
                changed();
            });
        });
    }

    private void changed() {
        for (Map.Entry<Plugin, Runnable> l : listeners) {
            if (!l.getKey().isEnabled()) {
                listeners.remove(l); // disabled since: a new enable registers again
                continue;
            }
            try {
                l.getValue().run();
            } catch (RuntimeException e) {
                core.getLogger().log(Level.WARNING, l.getKey().getName() + " failed to apply new worth.yml prices", e);
            }
        }
    }

    /** @return the prices, or null if the file exists but can't be parsed */
    private Map<Material, Double> read() {
        if (!file.isFile()) return Map.of();
        YamlConfiguration y = new YamlConfiguration();
        try {
            y.load(file);
        } catch (Exception e) {
            core.getLogger().log(Level.WARNING, "EssentialsX worth.yml has a YAML error; keeping the previous sell prices.", e);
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
