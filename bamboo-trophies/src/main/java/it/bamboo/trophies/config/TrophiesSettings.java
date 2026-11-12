package it.bamboo.trophies.config;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;

/** {@code config.yml}, parsed once per (re)load so menus and listeners never re-read the file. */
public final class TrophiesSettings {

    public final boolean autoReload;

    public final String showcaseTitle;
    public final int rows;
    public final String emptyName;
    public final Material emptyMaterial;
    private final Map<Integer, Material> slotMaterials;
    public final Material lockedMaterial;
    public final String lockedName;
    public final List<String> lockedLore;
    public final boolean glowAvailable;

    public final boolean particlesEnabled;
    public final int minClientProtocol;
    public final int particleTicks;
    public final double sphereRadius;
    public final int particlesPerTick;

    private TrophiesSettings(FileConfiguration c, Logger log) {
        autoReload = c.getBoolean("auto-reload", true);

        showcaseTitle = c.getString("showcase.title", "&6Trophy Showcase");
        rows = Math.max(1, Math.min(6, c.getInt("showcase.rows", 3)));
        emptyName = c.getString("showcase.empty-slot.name", "&7— Empty —");
        emptyMaterial = material(c.getString("showcase.empty-slot.material"), Material.GRAY_STAINED_GLASS_PANE, log, "showcase.empty-slot.material");
        slotMaterials = new HashMap<>();
        ConfigurationSection slots = c.getConfigurationSection("showcase.empty-slot.slots");
        if (slots != null) {
            for (String key : slots.getKeys(false)) {
                try {
                    int slot = Integer.parseInt(key.trim());
                    Material m = material(slots.getString(key), null, log, "showcase.empty-slot.slots." + key);
                    if (m != null) slotMaterials.put(slot, m);
                } catch (NumberFormatException e) {
                    log.warning("config.yml showcase.empty-slot.slots: '" + key + "' is not a slot number.");
                }
            }
        }
        lockedMaterial = material(c.getString("showcase.locked-slot.material"), Material.BARRIER, log, "showcase.locked-slot.material");
        lockedName = c.getString("showcase.locked-slot.name", "&c✖ Locked");
        lockedLore = List.copyOf(c.getStringList("showcase.locked-slot.lore"));
        glowAvailable = c.getBoolean("showcase.unlocked-slot-glow", true);

        particlesEnabled = c.getBoolean("particles.enabled", true);
        minClientProtocol = Math.max(0, c.getInt("particles.min-client-protocol", 757));
        particleTicks = Math.max(1, c.getInt("particles.duration-seconds", 4)) * 20;
        sphereRadius = Math.max(0.1, c.getDouble("particles.sphere-radius", 1.5));
        particlesPerTick = Math.max(1, c.getInt("particles.particles-per-tick", 15));
    }

    public static TrophiesSettings load(FileConfiguration config, Logger log) {
        return new TrophiesSettings(config, log);
    }

    public int maxSlots() {
        return rows * 9;
    }

    /** The block for an empty showcase slot: its own colour, else {@code empty-slot.material}. */
    public Material emptyMaterial(int slot) {
        return slotMaterials.getOrDefault(slot, emptyMaterial);
    }

    /** Parses an item material; logs and returns {@code def} when the name is not a usable item. */
    public static Material material(String name, Material def, Logger log, String path) {
        if (name == null || name.isBlank()) return def;
        Material m = Material.matchMaterial(name.trim());
        if (m != null && m.isItem()) return m;
        if (log != null) log.warning("config.yml " + path + ": '" + name + "' is not an item; using " + (def == null ? "the default" : def.name()) + ".");
        return def;
    }
}
