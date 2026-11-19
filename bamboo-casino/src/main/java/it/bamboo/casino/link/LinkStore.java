package it.bamboo.casino.link;

import it.bamboo.core.config.YamlFile;
import it.bamboo.core.util.BlockPos;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * {@code links.yml}: blocks that open a game when right-clicked ({@code /casino link <game>}), for building a casino
 * floor with real machines and tables.
 * <pre>
 * links:
 *   "&lt;world uuid&gt;;10;64;-20": slots:fruits
 * </pre>
 */
public final class LinkStore {

    private final YamlFile file;
    private final Map<BlockPos, String> links = new HashMap<>();

    public LinkStore(JavaPlugin plugin) {
        this.file = new YamlFile(plugin, "links.yml", false);
        load(plugin);
    }

    public void reload() {
        file.reload();
        links.clear();
        load(null);
    }

    private void load(JavaPlugin plugin) {
        ConfigurationSection s = file.get().getConfigurationSection("links");
        if (s == null) return;
        for (String key : s.getKeys(false)) {
            BlockPos pos = parse(key);
            String target = s.getString(key);
            if (pos == null || target == null || target.isBlank()) {
                if (plugin != null) plugin.getLogger().warning("links.yml: '" + key + "' is not a valid link; skipped.");
                continue;
            }
            links.put(pos, target.trim());
        }
    }

    static BlockPos parse(String key) {
        String[] p = key.split(";");
        if (p.length != 4) return null;
        try {
            return new BlockPos(UUID.fromString(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2]), Integer.parseInt(p[3]));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    static String key(BlockPos pos) {
        return pos.world() + ";" + pos.x() + ";" + pos.y() + ";" + pos.z();
    }

    public String get(BlockPos pos) {
        return links.get(pos);
    }

    public void set(BlockPos pos, String target) {
        links.put(pos, target);
        save();
    }

    /** @return the target the block had, or null */
    public String remove(BlockPos pos) {
        String old = links.remove(pos);
        if (old != null) save();
        return old;
    }

    public int size() {
        return links.size();
    }

    private void save() {
        file.get().set("links", null);
        for (Map.Entry<BlockPos, String> e : links.entrySet()) file.get().set("links." + key(e.getKey()), e.getValue());
        file.saveAsync();
    }
}
