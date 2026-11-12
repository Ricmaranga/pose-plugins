package it.bamboo.spawners.config;

import it.bamboo.core.config.YamlFile;
import it.bamboo.spawners.model.AccessRule;
import it.bamboo.spawners.model.Availability;
import it.bamboo.spawners.model.Feature;
import it.bamboo.spawners.model.LevelTrack;
import it.bamboo.spawners.model.SpawnerLevel;
import it.bamboo.spawners.model.StorageTier;
import it.bamboo.spawners.model.UnlockScope;
import it.bamboo.core.economy.Price;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.EntityType;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * {@code upgrades.yml}: level tracks (default + per-mob overrides) and feature rules.
 * Editable from the admin GUI; every save bumps {@link #revision()} so already-placed spawners re-apply their stats.
 */
public final class UpgradeConfig {

    private final JavaPlugin plugin;
    private final YamlFile file;
    private final Map<String, LevelTrack> tracks = new LinkedHashMap<>();
    private final Map<Feature, AccessRule> features = new EnumMap<>(Feature.class);
    private final List<StorageTier> storageTiers = new ArrayList<>();
    private boolean scaleLevelCost = true;
    private boolean scaleFeatureCost = false;
    private boolean scaleStorageCost = true;
    private int revision;

    public UpgradeConfig(JavaPlugin plugin) {
        this.plugin = plugin;
        this.file = new YamlFile(plugin, "upgrades.yml", false);
        parse();
    }

    public void reload() {
        file.reload();
        parse();
    }

    private void parse() {
        YamlConfiguration y = file.get();
        tracks.clear();
        features.clear();
        scaleLevelCost = y.getBoolean("cost-scales-with-stack.levels", true);
        scaleFeatureCost = y.getBoolean("cost-scales-with-stack.features", false);
        scaleStorageCost = y.getBoolean("cost-scales-with-stack.storage", true);

        ConfigurationSection ts = y.getConfigurationSection("tracks");
        if (ts != null) {
            for (String key : ts.getKeys(false)) {
                String id = normalizeTrackId(key);
                if (id == null) {
                    plugin.getLogger().warning("upgrades.yml: track '" + key + "' is not 'default' or a valid entity type; skipped.");
                    continue;
                }
                tracks.put(id, parseTrack(id, ts.getConfigurationSection(key)));
            }
        }
        if (!tracks.containsKey(LevelTrack.DEFAULT_ID)) {
            plugin.getLogger().warning("upgrades.yml has no 'default' track; using a single vanilla level.");
            tracks.put(LevelTrack.DEFAULT_ID, new LevelTrack(LevelTrack.DEFAULT_ID, List.of(SpawnerLevel.VANILLA)));
        }
        for (Feature f : Feature.values()) {
            features.put(f, AccessRule.load(y.getConfigurationSection("features." + f.key()), f.defaultRule()));
        }
        storageTiers.clear();
        // A file from before storage upgrades existed has no section: use the jar's default tiers.
        // "storage-upgrades: {}" means no storage upgrades.
        ConfigurationSection ss = y.contains(STORAGE_KEY, true) ? y.getConfigurationSection(STORAGE_KEY) : defaultStorageSection();
        storageTiers.addAll(parseStorageTiers(ss));
        revision++;
    }

    private static final String STORAGE_KEY = "storage-upgrades";

    private ConfigurationSection defaultStorageSection() {
        try (InputStream in = plugin.getResource("upgrades.yml")) {
            if (in == null) return null;
            return YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8)).getConfigurationSection(STORAGE_KEY);
        } catch (java.io.IOException e) {
            return null;
        }
    }

    /** Tiers keyed "1", "2", ...; sorted and renumbered like levels. A tier never has fewer slots than the one before. */
    private List<StorageTier> parseStorageTiers(ConfigurationSection s) {
        List<StorageTier> out = new ArrayList<>();
        if (s == null) return out;
        TreeMap<Integer, ConfigurationSection> sorted = new TreeMap<>();
        for (String key : s.getKeys(false)) {
            try {
                sorted.put(Integer.parseInt(key.trim()), s.getConfigurationSection(key));
            } catch (NumberFormatException e) {
                plugin.getLogger().warning("upgrades.yml: storage upgrade '" + key + "' is not a number; skipped.");
            }
        }
        int n = 1;
        int previous = 0;
        for (ConfigurationSection ts : sorted.values()) {
            StorageTier t = StorageTier.load(n++, ts, previous);
            if (t.extraSlots() < previous) {
                plugin.getLogger().warning("upgrades.yml: storage upgrade " + t.tier() + " has fewer extra slots than the one before; using " + previous + ".");
                t = t.withSlots(previous);
            }
            out.add(t);
            previous = t.extraSlots();
        }
        return out;
    }

    private LevelTrack parseTrack(String id, ConfigurationSection s) {
        // Levels are keyed "1", "2", ...; sorted numerically and renumbered so gaps can't break anything.
        TreeMap<Integer, ConfigurationSection> sorted = new TreeMap<>();
        if (s != null) {
            for (String key : s.getKeys(false)) {
                try {
                    sorted.put(Integer.parseInt(key.trim()), s.getConfigurationSection(key));
                } catch (NumberFormatException e) {
                    plugin.getLogger().warning("upgrades.yml: track '" + id + "' has a non-numeric level '" + key + "'; skipped.");
                }
            }
        }
        List<SpawnerLevel> list = new ArrayList<>();
        SpawnerLevel previous = SpawnerLevel.VANILLA;
        int n = 1;
        for (ConfigurationSection ls : sorted.values()) {
            SpawnerLevel lvl = SpawnerLevel.load(n++, ls, previous);
            list.add(lvl);
            previous = lvl;
        }
        return new LevelTrack(id, list);
    }

    /** "default" or an upper-case entity type name; null if invalid. */
    public static String normalizeTrackId(String key) {
        if (key == null) return null;
        if (key.equalsIgnoreCase(LevelTrack.DEFAULT_ID)) return LevelTrack.DEFAULT_ID;
        try {
            return EntityType.valueOf(key.trim().toUpperCase(Locale.ROOT)).name();
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** Writes the in-memory state to upgrades.yml (async) and bumps the revision. */
    public void save() {
        YamlConfiguration y = file.get();
        y.set("cost-scales-with-stack.levels", scaleLevelCost);
        y.set("cost-scales-with-stack.features", scaleFeatureCost);
        y.set("cost-scales-with-stack.storage", scaleStorageCost);
        y.set("tracks", null);
        for (LevelTrack t : tracks.values()) {
            for (SpawnerLevel l : t.levels()) {
                ConfigurationSection ls = y.createSection("tracks." + t.id() + "." + l.level());
                l.save(ls);
            }
        }
        for (Map.Entry<Feature, AccessRule> e : features.entrySet()) {
            ConfigurationSection fs = y.getConfigurationSection("features." + e.getKey().key());
            if (fs == null) fs = y.createSection("features." + e.getKey().key());
            e.getValue().save(fs);
        }
        y.set(STORAGE_KEY, null);
        ConfigurationSection ss = y.createSection(STORAGE_KEY);
        for (StorageTier t : storageTiers) t.save(ss.createSection(String.valueOf(t.tier())));
        file.saveAsync();
        revision++;
    }

    // ------------------------------------------------------------------ access

    public LevelTrack track(EntityType type) {
        LevelTrack t = type == null ? null : tracks.get(type.name());
        return t != null ? t : tracks.get(LevelTrack.DEFAULT_ID);
    }

    public LevelTrack trackById(String id) {
        return tracks.get(id);
    }

    public LevelTrack defaultTrack() {
        return tracks.get(LevelTrack.DEFAULT_ID);
    }

    public Collection<LevelTrack> tracks() {
        return tracks.values();
    }

    /** Creates a per-mob track as a copy of the default one (no-op if it exists). */
    public LevelTrack createOverride(EntityType type) {
        return tracks.computeIfAbsent(type.name(), k -> defaultTrack().copy(k));
    }

    public boolean removeOverride(String id) {
        if (LevelTrack.DEFAULT_ID.equals(id)) return false;
        return tracks.remove(id) != null;
    }

    /** Highest level of any track (used to validate {@code level-<n>} unlock ids). */
    public int highestLevel() {
        int max = 1;
        for (LevelTrack t : tracks.values()) max = Math.max(max, t.maxLevel());
        return max;
    }

    public AccessRule feature(Feature feature) {
        return features.get(feature);
    }

    public void setFeature(Feature feature, AccessRule rule) {
        features.put(feature, rule);
    }

    public boolean scaleLevelCost() {
        return scaleLevelCost;
    }

    public boolean scaleFeatureCost() {
        return scaleFeatureCost;
    }

    public void setScaleLevelCost(boolean v) {
        scaleLevelCost = v;
    }

    public void setScaleFeatureCost(boolean v) {
        scaleFeatureCost = v;
    }

    public int revision() {
        return revision;
    }

    // ------------------------------------------------------------------ storage upgrades

    public List<StorageTier> storageTiers() {
        return List.copyOf(storageTiers);
    }

    /** Tier {@code n} (1-based), or null if there is none. */
    public StorageTier storageTier(int n) {
        return n >= 1 && n <= storageTiers.size() ? storageTiers.get(n - 1) : null;
    }

    public int maxStorageTier() {
        return storageTiers.size();
    }

    /** Extra slots of tier {@code n}, clamped to the tiers that exist (a deleted tier keeps the highest one left). */
    public int extraSlots(int n) {
        if (n <= 0 || storageTiers.isEmpty()) return 0;
        return storageTiers.get(Math.min(n, storageTiers.size()) - 1).extraSlots();
    }

    public void setStorageTier(StorageTier t) {
        if (t.tier() >= 1 && t.tier() <= storageTiers.size()) storageTiers.set(t.tier() - 1, t);
    }

    /** Adds a tier after the last one: 9 more slots than it, disabled and free so nothing is given away. */
    public StorageTier addStorageTier() {
        int previous = storageTiers.isEmpty() ? 0 : storageTiers.get(storageTiers.size() - 1).extraSlots();
        StorageTier t = new StorageTier(storageTiers.size() + 1, previous + 9, AccessRule.OPEN.withEnabled(false));
        storageTiers.add(t);
        return t;
    }

    /** Removes the last tier (spawners above it keep the highest tier left). */
    public boolean removeLastStorageTier() {
        if (storageTiers.isEmpty()) return false;
        storageTiers.remove(storageTiers.size() - 1);
        return true;
    }

    public boolean scaleStorageCost() {
        return scaleStorageCost;
    }

    public void setScaleStorageCost(boolean v) {
        scaleStorageCost = v;
    }
}
