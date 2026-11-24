package it.bamboo.core.gui;

import it.bamboo.core.BambooCore;
import it.bamboo.core.config.YamlFile;
import it.bamboo.core.economy.Price;
import it.bamboo.core.plugin.BambooPlugin;
import it.bamboo.core.text.Messages;
import it.bamboo.core.text.Text;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A plugin's {@code gui.yml}: titles, sizes, materials and every button of its themed menus (admin editors are not
 * themed). Every Bamboo plugin gets one from {@link it.bamboo.core.plugin.BambooPlugin#gui()}; a plugin without a
 * gui.yml simply gets the built-in defaults.
 * <p>
 * Every lookup takes a default, so a key missing from gui.yml still works. Templates and materials are cached per
 * path and the cache is cleared on {@link #reload()}; an invalid material is logged once per reload.
 */
public final class GuiConfig {

    private final JavaPlugin plugin;
    private final YamlFile file;
    private final Map<String, ItemTemplate> templates = new HashMap<>();
    private final Map<String, Material> materials = new HashMap<>();

    public GuiConfig(JavaPlugin plugin, String fileName) {
        this.plugin = plugin;
        this.file = new YamlFile(plugin, fileName, true);
    }

    public void reload() {
        file.reload();
        templates.clear();
        materials.clear();
    }

    // ------------------------------------------------------------------ plain values

    public String title(String menu, String def) {
        return file.get().getString(menu + ".title", def);
    }

    /** {@code <menu>.rows}, kept between 1 and 6. */
    public int rows(String menu, int def) {
        return Math.max(1, Math.min(6, file.get().getInt(menu + ".rows", def)));
    }

    public ConfigurationSection section(String path) {
        return file.get().getConfigurationSection(path);
    }

    public String string(String path, String def) {
        return file.get().getString(path, def);
    }

    /** The list at {@code path}, empty if missing. */
    public List<String> lines(String path) {
        return file.get().getStringList(path);
    }

    /** The list at {@code path}, or {@code def} if there is none. */
    public List<String> lines(String path, List<String> def) {
        return file.get().isList(path) ? file.get().getStringList(path) : def;
    }

    public int number(String path, int def) {
        return file.get().getInt(path, def);
    }

    public boolean flag(String path, boolean def) {
        return file.get().getBoolean(path, def);
    }

    // ------------------------------------------------------------------ items

    /** Template at {@code path}; {@code def} is used for missing fields (and an invalid material is logged). */
    public ItemTemplate template(String path, ItemTemplate def) {
        return templates.computeIfAbsent(path, p -> {
            ConfigurationSection s = file.get().getConfigurationSection(p);
            if (s != null && !ItemTemplate.isValidMaterial(s)) {
                plugin.getLogger().warning(file.name() + " " + p + ": invalid material '" + s.getString("material") + "'.");
            }
            return ItemTemplate.from(s, def);
        });
    }

    /** A plain material setting; {@code NONE} gives {@code AIR} (no item, e.g. no filler). */
    public Material material(String path, Material def) {
        return materials.computeIfAbsent(path, p -> {
            String m = file.get().getString(p, def.name());
            if (m.equalsIgnoreCase("none")) return Material.AIR;
            Material parsed = Material.matchMaterial(m);
            if (parsed == null || (!parsed.isAir() && !parsed.isItem())) {
                plugin.getLogger().warning(file.name() + " " + p + ": invalid material '" + m + "'.");
                return def;
            }
            return parsed;
        });
    }

    /** {@code <menu>.filler}: the background of a menu ({@code NONE} = no background). */
    public Material filler(String menu, Material def) {
        return material(menu + ".filler", def);
    }

    /** {@code <menu>.back}: the "← Back" arrow every themed menu uses. Add the click handler and build. */
    public ItemTemplate back(String menu, int defaultSlot) {
        return template(menu + ".back", ItemTemplate.of(defaultSlot, Material.ARROW, "&c← Back"));
    }

    /** {@code <menu>.close}: the "Close" barrier every themed menu uses. Add the click handler and build. */
    public ItemTemplate close(String menu, int defaultSlot) {
        return template(menu + ".close", ItemTemplate.of(defaultSlot, Material.BARRIER, "&cClose"));
    }

    /**
     * A price as lore: one {@code cost-line} per cost (default {@code "&8 • &f{cost}"}, {@code {cost}} already
     * formatted by its currency), joined with newlines so a {@code {costs}} lore line expands into several lines.
     * A free price gives the {@code economy.free} message (the plugin's own, else bbCore's).
     */
    public String costLines(Price price) {
        if (price.isFree()) {
            Messages m = plugin instanceof BambooPlugin bp && bp.messages() != null ? bp.messages() : BambooCore.get().messages();
            return m.get("economy.free");
        }
        String format = string("cost-line", "&8 • &f{cost}");
        StringBuilder sb = new StringBuilder();
        for (String cost : price.describe(BambooCore.get().currencies())) {
            if (!sb.isEmpty()) sb.append('\n');
            sb.append(Text.apply(format, "cost", cost));
        }
        return sb.toString();
    }
}
