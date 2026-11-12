package it.bamboo.spawners.config;

import it.bamboo.core.config.YamlFile;
import it.bamboo.core.gui.ItemTemplate;
import it.bamboo.spawners.model.AccessRule;
import it.bamboo.spawners.model.BulkDiscounts;
import it.bamboo.spawners.model.ShopCategory;
import it.bamboo.spawners.model.ShopEntry;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.EntityType;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * {@code shop.yml}: categories and the spawners sold in each. Entry ids are unique across the whole shop,
 * because they are part of the unlock id ({@code shop-<entry>}).
 */
public final class ShopConfig {

    private static final String DISCOUNTS_KEY = "bulk-discounts";
    /** Written above the key when the in-game editor adds it to a shop.yml that didn't have it. */
    private static final List<String> DISCOUNTS_COMMENT = List.of(
            " Bulk discounts: buying several spawners at once costs less. The best tier reached applies to the",
            " whole purchase. An entry can have its own bulk-discounts list instead ([] = no discount for it).");

    private final JavaPlugin plugin;
    private final YamlFile file;
    private final Map<String, ShopCategory> categories = new LinkedHashMap<>();
    private String title = "&8Spawner Shop";
    private int rows = 3;
    private BulkDiscounts discounts = BulkDiscounts.NONE;

    public ShopConfig(JavaPlugin plugin) {
        this.plugin = plugin;
        this.file = new YamlFile(plugin, "shop.yml", false);
        parse();
    }

    public void reload() {
        file.reload();
        parse();
    }

    private void parse() {
        YamlConfiguration y = file.get();
        categories.clear();
        title = y.getString("title", "&8Spawner Shop");
        rows = Math.max(1, Math.min(6, y.getInt("rows", 3)));
        BulkDiscounts global = BulkDiscounts.load(y, DISCOUNTS_KEY);
        discounts = global == null ? BulkDiscounts.NONE : global;
        ConfigurationSection cs = y.getConfigurationSection("categories");
        if (cs == null) return;
        java.util.Set<String> seen = new java.util.HashSet<>();
        int autoSlot = 10;
        for (String catId : cs.getKeys(false)) {
            ConfigurationSection c = cs.getConfigurationSection(catId);
            if (c == null) continue;
            ItemTemplate icon = ItemTemplate.from(c.getConfigurationSection("icon"),
                    ItemTemplate.of(autoSlot++, Material.SPAWNER, "&e" + catId));
            ShopCategory cat = new ShopCategory(catId, c.getString("title", "&8" + catId), icon);
            ConfigurationSection es = c.getConfigurationSection("entries");
            if (es != null) {
                for (String entryId : es.getKeys(false)) {
                    ConfigurationSection e = es.getConfigurationSection(entryId);
                    if (e == null) continue;
                    String id = entryId.toLowerCase(Locale.ROOT);
                    if (!seen.add(id)) {
                        plugin.getLogger().warning("shop.yml: duplicate entry id '" + entryId + "' (ids must be unique across categories); skipped.");
                        continue;
                    }
                    EntityType type;
                    try {
                        type = EntityType.valueOf(e.getString("entity", "").trim().toUpperCase(Locale.ROOT));
                    } catch (IllegalArgumentException ex) {
                        plugin.getLogger().warning("shop.yml: entry '" + entryId + "' has an unknown entity '" + e.getString("entity") + "'; skipped.");
                        continue;
                    }
                    ItemTemplate entryIcon = e.isConfigurationSection("icon")
                            ? ItemTemplate.from(e.getConfigurationSection("icon"), ItemTemplate.of(-1, Material.SPAWNER, "&e{type} Spawner"))
                            : null;
                    cat.entries().add(new ShopEntry(id, catId, type, Math.max(1, e.getInt("level", 1)),
                            AccessRule.load(e, AccessRule.OPEN), entryIcon, e.getInt("slot", -1),
                            BulkDiscounts.load(e, DISCOUNTS_KEY)));
                }
            }
            categories.put(catId, cat);
        }
    }

    /** Saves categories/entries back to shop.yml (async). Category icons and custom entry icons are preserved. */
    public void save() {
        YamlConfiguration y = file.get();
        boolean hadDiscounts = y.contains(DISCOUNTS_KEY, true);
        discounts.save(y, DISCOUNTS_KEY);
        if (!hadDiscounts) y.setComments(DISCOUNTS_KEY, DISCOUNTS_COMMENT);
        for (ShopCategory cat : categories.values()) {
            String base = "categories." + cat.id() + ".entries";
            // Keep each entry's custom icon section, rewrite everything else.
            Map<String, Object> icons = new LinkedHashMap<>();
            ConfigurationSection old = y.getConfigurationSection(base);
            if (old != null) {
                for (String k : old.getKeys(false)) {
                    ConfigurationSection ic = old.getConfigurationSection(k + ".icon");
                    if (ic != null) icons.put(k.toLowerCase(Locale.ROOT), ic.getValues(true));
                }
            }
            y.set(base, null);
            for (ShopEntry e : cat.entries()) {
                ConfigurationSection s = y.createSection(base + "." + e.id());
                s.set("entity", e.type().name());
                s.set("level", e.level());
                s.set("slot", e.slot());
                e.rule().save(s);
                if (e.discounts() != null) e.discounts().save(s, DISCOUNTS_KEY);
                Object icon = icons.get(e.id());
                if (icon instanceof Map<?, ?> map) {
                    ConfigurationSection is = s.createSection("icon");
                    for (Map.Entry<?, ?> me : map.entrySet()) is.set(String.valueOf(me.getKey()), me.getValue());
                }
            }
        }
        file.saveAsync();
    }

    public String title() {
        return title;
    }

    /** The shop-wide bulk discounts (used by entries without their own list). */
    public BulkDiscounts discounts() {
        return discounts;
    }

    public void setDiscounts(BulkDiscounts d) {
        this.discounts = d == null ? BulkDiscounts.NONE : d;
    }

    /** The bulk discounts that apply to this entry: its own list, or the shop's. */
    public BulkDiscounts discountsFor(ShopEntry entry) {
        return entry.discounts() != null ? entry.discounts() : discounts;
    }

    public int rows() {
        return rows;
    }

    public List<ShopCategory> categories() {
        return new ArrayList<>(categories.values());
    }

    public ShopCategory category(String id) {
        return categories.get(id);
    }

    public ShopEntry entry(String entryId) {
        for (ShopCategory c : categories.values()) {
            ShopEntry e = c.entry(entryId);
            if (e != null) return e;
        }
        return null;
    }

    public List<ShopEntry> allEntries() {
        List<ShopEntry> all = new ArrayList<>();
        for (ShopCategory c : categories.values()) all.addAll(c.entries());
        return all;
    }

    /** A new unique entry id based on the entity name ({@code zombie}, {@code zombie_2}, ...). */
    public String freeEntryId(EntityType type) {
        String base = type.name().toLowerCase(Locale.ROOT);
        String id = base;
        int n = 2;
        while (entry(id) != null) id = base + "_" + n++;
        return id;
    }
}
