package it.bamboo.spawners.service;

import it.bamboo.core.text.Messages;
import it.bamboo.core.text.Text;
import org.bukkit.Material;
import org.bukkit.entity.EntityType;

/**
 * Display names for mobs and materials. Admins can translate any of them in messages.yml
 * ({@code entity-names.ZOMBIE: "Zombi"}, {@code material-names.ROTTEN_FLESH: "Carne marcia"});
 * otherwise the enum name is prettified ({@code ZOMBIFIED_PIGLIN -> "Zombified Piglin"}).
 */
public final class Names {

    private final Messages messages;

    public Names(Messages messages) {
        this.messages = messages;
    }

    public String entity(EntityType type) {
        if (type == null) return "?";
        String key = "entity-names." + type.name();
        return messages.has(key) ? messages.raw(key, type.name()) : Text.prettify(type.name());
    }

    public String material(Material material) {
        if (material == null) return "?";
        String key = "material-names." + material.name();
        return messages.has(key) ? messages.raw(key, material.name()) : Text.prettify(material.name());
    }

    /** The spawn egg for a mob, or SPAWNER if it has none (e.g. Giant, Illusioner). */
    public static Material eggOf(EntityType type) {
        if (type == null) return Material.SPAWNER;
        Material m = Material.matchMaterial(type.name() + "_SPAWN_EGG");
        return m == null ? Material.SPAWNER : m;
    }
}
