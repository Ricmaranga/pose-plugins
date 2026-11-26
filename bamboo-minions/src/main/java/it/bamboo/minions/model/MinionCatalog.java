package it.bamboo.minions.model;

import it.bamboo.core.economy.Price;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.logging.Logger;

/**
 * {@code minions.yml}: the minion types and the tiers they share. A broken entry is skipped with a warning; the
 * rest still loads.
 */
public final class MinionCatalog {

    private final Map<String, MinionType> types;
    private final List<Tier> tiers;

    private MinionCatalog(Map<String, MinionType> types, List<Tier> tiers) {
        this.types = Collections.unmodifiableMap(types);
        this.tiers = List.copyOf(tiers);
    }

    public static MinionCatalog read(ConfigurationSection root, Logger log) {
        Map<String, MinionType> types = new LinkedHashMap<>();
        List<String> wrongSoil = new ArrayList<>();
        ConfigurationSection ts = root.getConfigurationSection("types");
        if (ts != null) {
            for (String key : ts.getKeys(false)) {
                ConfigurationSection s = ts.getConfigurationSection(key);
                if (s == null) continue;
                MinionType t = type(key.toLowerCase(Locale.ROOT), s, log, wrongSoil);
                if (t != null) types.put(t.id(), t);
            }
        }
        if (types.isEmpty()) log.warning("minions.yml has no valid minion types.");
        if (!wrongSoil.isEmpty()) {
            log.warning("minions.yml: soil these crops don't grow on in vanilla is ignored (you can delete it from the file): "
                    + String.join(", ", wrongSoil) + ".");
        }
        return new MinionCatalog(types, tiers(root.getConfigurationSection("tiers"), log));
    }

    /** @param wrongSoil gets "wheat (DIRT, GRASS_BLOCK)" for soil the crop can't grow on, which is ignored */
    private static MinionType type(String id, ConfigurationSection s, Logger log, List<String> wrongSoil) {
        String where = "minions.yml types." + id;
        Material crop = Material.matchMaterial(s.getString("crop", ""));
        if (!Materials.isBlock(crop)) {
            log.warning(where + ": 'crop' must be a block, e.g. WHEAT; skipped.");
            return null;
        }
        Set<Material> soil = new LinkedHashSet<>();
        for (String name : s.getStringList("soil")) {
            Material m = Material.matchMaterial(name);
            if (Materials.isBlock(m)) soil.add(m);
            else log.warning(where + ".soil: '" + name + "' is not a block; ignored.");
        }
        // Vanilla decides: wheat never grows on dirt, even if the file says so (the first minions.yml did, to till it).
        Growth growth = Growth.of(crop);
        Set<Material> allowed = growth.allowedSoil();
        if (allowed != null) {
            List<String> wrong = new ArrayList<>();
            for (Material m : soil) {
                // Dirt is fine for a melon minion: its melons grow there, next to the stems on the farmland.
                if (!allowed.contains(m) && !(growth == Growth.STEM && Growth.isFruitSoil(m))) wrong.add(m.name());
            }
            if (!wrong.isEmpty()) wrongSoil.add(id + " (" + String.join(", ", wrong) + ")");
            soil.retainAll(allowed);
        }
        if (soil.isEmpty()) soil.addAll(growth.defaultSoil());

        List<Drop> drops = new ArrayList<>();
        for (Map<?, ?> d : s.getMapList("drops")) {
            Material item = Material.matchMaterial(String.valueOf(d.get("item")));
            int[] amount = Drop.parseAmount(d.containsKey("amount") ? d.get("amount") : 1);
            if (!Materials.isItem(item) || amount == null) {
                log.warning(where + ".drops: " + d + " needs an item and an amount like 1 or 1-3; skipped.");
                continue;
            }
            drops.add(new Drop(item, amount[0], amount[1], Drop.parseChance(d.get("chance"), 1)));
        }
        if (drops.isEmpty()) {
            log.warning(where + ": no valid drops; skipped.");
            return null;
        }

        Material icon = Material.matchMaterial(s.getString("icon", ""));
        if (!Materials.isItem(icon)) icon = drops.get(0).item();
        Price price = s.contains("price") ? Price.fromConfig(s.get("price")) : null;
        String name = s.getString("name", "&f" + Character.toUpperCase(id.charAt(0)) + id.substring(1).replace('_', ' ') + " Minion");
        return new MinionType(id, name, icon, crop, soil, s.getDouble("harvest-time", 1),
                drops, color(s.getString("color", ""), where, log), s.getString("head", "owner").trim(), price);
    }

    /** {@code "#E8C547"} as a colour (white if invalid). */
    static Color color(String hex, String where, Logger log) {
        String h = hex == null ? "" : hex.trim();
        if (h.startsWith("#")) h = h.substring(1);
        if (h.isEmpty()) return Color.WHITE;
        try {
            return Color.fromRGB(Integer.parseInt(h, 16) & 0xFFFFFF);
        } catch (NumberFormatException e) {
            log.warning(where + ".color: '" + hex + "' is not a colour like #E8C547; using white.");
            return Color.WHITE;
        }
    }

    private static List<Tier> tiers(ConfigurationSection s, Logger log) {
        TreeMap<Integer, ConfigurationSection> sorted = new TreeMap<>();
        if (s != null) {
            for (String key : s.getKeys(false)) {
                ConfigurationSection t = s.getConfigurationSection(key);
                try {
                    if (t != null) sorted.put(Integer.parseInt(key.trim()), t);
                } catch (NumberFormatException e) {
                    log.warning("minions.yml tiers." + key + ": tiers are numbered 1, 2, 3...; skipped.");
                }
            }
        }
        List<Tier> out = new ArrayList<>();
        for (ConfigurationSection t : sorted.values()) {
            Material tool = Material.matchMaterial(t.getString("tool", "WOODEN_HOE"));
            out.add(new Tier(out.size() + 1, t.getDouble("seconds", 30), t.getInt("storage", 128),
                    Price.fromConfig(t.get("cost")), Materials.isItem(tool) ? tool : Material.WOODEN_HOE));
        }
        if (out.isEmpty()) {
            log.warning("minions.yml has no tiers; using one tier (a harvest every 30 s, 128 items).");
            out.add(new Tier(1, 30, 128, Price.FREE, Material.WOODEN_HOE));
        }
        return out;
    }

    // ------------------------------------------------------------------ access

    /** @return the type, or null if minions.yml doesn't have it (any more) */
    public MinionType type(String id) {
        return id == null ? null : types.get(id.toLowerCase(Locale.ROOT));
    }

    public Collection<MinionType> types() {
        return types.values();
    }

    public int maxTier() {
        return tiers.size();
    }

    /** The tier, clamped to the ones that exist (a tier removed from the file falls back to the highest left). */
    public Tier tier(int level) {
        return tiers.get(Math.max(1, Math.min(level, tiers.size())) - 1);
    }

    public List<Tier> tiers() {
        return tiers;
    }
}
