package it.bamboo.casino.config;

import it.bamboo.core.config.YamlFile;
import it.bamboo.core.gui.ItemTemplate;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * {@code gui.yml}: titles, materials and texts of the menus. Every template has a built-in default in the code, so a
 * key missing from gui.yml still works. Templates are cached per path; the cache is cleared on reload.
 */
public final class GuiConfig {

    private final JavaPlugin plugin;
    private final YamlFile file;
    private final Map<String, ItemTemplate> cache = new HashMap<>();
    private final Map<String, Material> materials = new HashMap<>();

    public GuiConfig(JavaPlugin plugin) {
        this.plugin = plugin;
        this.file = new YamlFile(plugin, "gui.yml", true);
    }

    public void reload() {
        file.reload();
        cache.clear();
        materials.clear();
    }

    public String string(String path, String def) {
        return file.get().getString(path, def);
    }

    public List<String> lines(String path, List<String> def) {
        return file.get().isList(path) ? file.get().getStringList(path) : def;
    }

    public int number(String path, int def) {
        return file.get().getInt(path, def);
    }

    /** Template at {@code path}; {@code def} is used for missing fields (and an invalid material is logged once). */
    public ItemTemplate template(String path, ItemTemplate def) {
        return cache.computeIfAbsent(path, p -> {
            ConfigurationSection s = file.get().getConfigurationSection(p);
            if (s != null && !ItemTemplate.isValidMaterial(s)) {
                plugin.getLogger().warning("gui.yml " + p + ": invalid material '" + s.getString("material") + "'.");
            }
            return ItemTemplate.from(s, def);
        });
    }

    /** A plain material setting ({@code NONE} = air, for fillers). */
    public Material material(String path, Material def) {
        return materials.computeIfAbsent(path, p -> {
            String m = file.get().getString(p, def.name());
            if (m.equalsIgnoreCase("none")) return Material.AIR;
            Material parsed = Material.matchMaterial(m);
            if (parsed == null || (!parsed.isAir() && !parsed.isItem())) {
                plugin.getLogger().warning("gui.yml " + p + ": invalid material '" + m + "'.");
                return def;
            }
            return parsed;
        });
    }
}
