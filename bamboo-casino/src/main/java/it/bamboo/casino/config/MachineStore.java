package it.bamboo.casino.config;

import it.bamboo.casino.engine.slots.SlotCodec;
import it.bamboo.casino.engine.slots.SlotMachine;
import it.bamboo.core.config.YamlFile;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/** {@code slots.yml}: the slot machines. Not auto-updated, so machines an admin deletes stay deleted. */
public final class MachineStore {

    private static final Pattern ID = Pattern.compile("[a-z0-9_-]{1,32}");

    /** A machine: the game logic plus how it looks in the menus. */
    public record Machine(String id, String name, String icon, List<String> description, String permission,
                          GameSettings settings, SlotMachine engine) {
    }

    private final JavaPlugin plugin;
    private final YamlFile file;
    private final Supplier<GameSettings> slotsSettings;
    private Map<String, Machine> machines = Map.of();

    /** @param slotsSettings the current slots settings from config.yml, which machines inherit */
    public MachineStore(JavaPlugin plugin, Supplier<GameSettings> slotsSettings) {
        this.plugin = plugin;
        this.file = new YamlFile(plugin, "slots.yml", false);
        this.slotsSettings = slotsSettings;
        load();
    }

    public void reload() {
        file.reload();
        load();
    }

    private void load() {
        Map<String, Machine> out = new LinkedHashMap<>();
        ConfigurationSection root = file.get().getConfigurationSection("machines");
        if (root != null) {
            for (String key : root.getKeys(false)) {
                String id = key.toLowerCase(Locale.ROOT);
                ConfigurationSection s = root.getConfigurationSection(key);
                if (s == null) continue;
                if (!ID.matcher(id).matches()) {
                    plugin.getLogger().warning("slots.yml: machine id '" + key + "' must use a-z, 0-9, - and _ only; skipped.");
                    continue;
                }
                try {
                    SlotMachine engine = SlotCodec.parse(id, s);
                    GameSettings settings = GameSettings.from(s, slotsSettings.get());
                    out.put(id, new Machine(id, s.getString("name", id), s.getString("icon", "GOLD_BLOCK"),
                            s.getStringList("description"), s.getString("permission", ""), settings, engine));
                } catch (IllegalArgumentException e) {
                    plugin.getLogger().warning("slots.yml: machine '" + key + "' is broken (" + e.getMessage() + "); skipped.");
                }
            }
        }
        machines = Collections.unmodifiableMap(out);
    }

    public Machine get(String id) {
        return id == null ? null : machines.get(id.toLowerCase(Locale.ROOT));
    }

    public List<Machine> all() {
        return new ArrayList<>(machines.values());
    }

    public List<String> ids() {
        return new ArrayList<>(machines.keySet());
    }
}
