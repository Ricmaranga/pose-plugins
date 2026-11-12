package it.bamboo.spawners.config;

import it.bamboo.core.config.YamlFile;
import it.bamboo.core.gui.ItemTemplate;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * {@code gui.yml}: titles, sizes and every button of the player menus (the admin editor is not themed).
 * Templates are cached per path and the cache is cleared on reload.
 */
public final class GuiConfig {

    private final JavaPlugin plugin;
    private final YamlFile file;
    private final Map<String, ItemTemplate> cache = new HashMap<>();

    public GuiConfig(JavaPlugin plugin) {
        this.plugin = plugin;
        this.file = new YamlFile(plugin, "gui.yml", true);
    }

    public void reload() {
        file.reload();
        cache.clear();
    }

    public String title(String menu, String def) {
        return file.get().getString(menu + ".title", def);
    }

    public int rows(String menu, int def) {
        return Math.max(1, Math.min(6, file.get().getInt(menu + ".rows", def)));
    }

    public org.bukkit.configuration.ConfigurationSection section(String path) {
        return file.get().getConfigurationSection(path);
    }

    public String string(String path, String def) {
        return file.get().getString(path, def);
    }

    public List<String> lines(String path) {
        return file.get().getStringList(path);
    }

    public boolean flag(String path, boolean def) {
        return file.get().getBoolean(path, def);
    }

    /** Template at {@code path}; {@code def} is used for missing fields (and logged once if the material is invalid). */
    public ItemTemplate template(String path, ItemTemplate def) {
        return cache.computeIfAbsent(path, p -> {
            ConfigurationSection s = file.get().getConfigurationSection(p);
            if (s != null && !ItemTemplate.isValidMaterial(s)) {
                plugin.getLogger().warning("gui.yml " + p + ": invalid material '" + s.getString("material") + "'.");
            }
            return ItemTemplate.from(s, def);
        });
    }

    /** Filler material for a menu ({@code AIR}/{@code NONE} disables the filler). */
    public Material filler(String menu, Material def) {
        String m = file.get().getString(menu + ".filler", def.name());
        if (m.equalsIgnoreCase("none")) return Material.AIR;
        Material parsed = Material.matchMaterial(m);
        return parsed == null ? def : parsed;
    }
}
