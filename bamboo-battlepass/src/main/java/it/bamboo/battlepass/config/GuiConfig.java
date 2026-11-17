package it.bamboo.battlepass.config;

import it.bamboo.core.config.YamlFile;
import it.bamboo.core.gui.ItemTemplate;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * {@code gui.yml}: titles and every icon of the player menus (the admin editor is not themed).
 * Same shape as bbSpawners' gui.yml; templates are cached per path and the cache is cleared on reload.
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

    public String string(String path, String def) {
        return file.get().getString(path, def);
    }

    public List<String> lines(String path) {
        return file.get().getStringList(path);
    }

    public int number(String path, int def) {
        return file.get().getInt(path, def);
    }

    /** Template at {@code path}; {@code def} is used for missing fields (and an invalid material is logged). */
    public ItemTemplate template(String path, ItemTemplate def) {
        return cache.computeIfAbsent(path, p -> {
            ConfigurationSection s = file.get().getConfigurationSection(p);
            if (s != null && !ItemTemplate.isValidMaterial(s)) {
                plugin.getLogger().warning("gui.yml " + p + ": invalid material '" + s.getString("material") + "'.");
            }
            return ItemTemplate.from(s, def);
        });
    }

    /** Filler material for a menu ({@code NONE} disables the filler). */
    public Material filler(String menu, Material def) {
        String m = file.get().getString(menu + ".filler", def.name());
        if (m.equalsIgnoreCase("none")) return Material.AIR;
        Material parsed = Material.matchMaterial(m);
        return parsed == null ? def : parsed;
    }
}
