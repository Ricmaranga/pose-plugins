package it.bamboo.trophies.storage;

import it.bamboo.trophies.model.Trophy;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Reads and writes trophies in the Trophies 2.x {@code trophies.yml} format, so files from the old plugin load
 * unchanged. Missing fields get the same defaults the old plugin used.
 */
public final class TrophyCodec {

    private TrophyCodec() {
    }

    /** @param root the file's root; trophies live under {@code trophies.<id>} */
    public static Map<String, Trophy> read(ConfigurationSection root) {
        Map<String, Trophy> out = new LinkedHashMap<>();
        ConfigurationSection section = root.getConfigurationSection("trophies");
        if (section == null) return out;
        for (String id : section.getKeys(false)) {
            ConfigurationSection t = section.getConfigurationSection(id);
            if (t == null) continue;
            Color color = Color.fromRGB(channel(t.getInt("particle-color.r", 255)),
                    channel(t.getInt("particle-color.g", 215)), channel(t.getInt("particle-color.b", 0)));
            out.put(id, new Trophy(id,
                    t.getString("name", "&eTrophy"),
                    t.getInt("slot", 0),
                    material(t.getString("material"), Material.GOLD_BLOCK),
                    t.getStringList("lore"),
                    t.getString("custom-head-texture"),
                    color,
                    mode(t.getString("placement-mode")),
                    material(t.getString("locked-material"), null)));
        }
        return out;
    }

    /** Replaces the {@code trophies} section with these trophies. */
    public static void write(ConfigurationSection root, Collection<Trophy> trophies) {
        root.set("trophies", null);
        for (Trophy t : trophies) {
            String p = "trophies." + t.id();
            root.set(p + ".name", t.name());
            root.set(p + ".slot", t.slot());
            root.set(p + ".material", t.material().name());
            root.set(p + ".lore", t.lore());
            root.set(p + ".custom-head-texture", t.customHeadTexture());
            root.set(p + ".particle-color.r", t.particleColor().getRed());
            root.set(p + ".particle-color.g", t.particleColor().getGreen());
            root.set(p + ".particle-color.b", t.particleColor().getBlue());
            root.set(p + ".placement-mode", t.placementMode().name());
            root.set(p + ".locked-material", t.lockedMaterial() == null ? null : t.lockedMaterial().name());
        }
    }

    private static int channel(int v) {
        return Math.max(0, Math.min(255, v));
    }

    private static Material material(String name, Material def) {
        if (name == null || name.isBlank()) return def;
        Material m = Material.matchMaterial(name.trim());
        return m == null ? def : m;
    }

    private static Trophy.PlacementMode mode(String name) {
        if (name == null) return Trophy.PlacementMode.UNLOCK_REQUIRED;
        try {
            return Trophy.PlacementMode.valueOf(name.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return Trophy.PlacementMode.UNLOCK_REQUIRED;
        }
    }
}
