package it.bamboo.battlepass.storage;

import it.bamboo.battlepass.BambooBattlepass;
import it.bamboo.battlepass.model.Lane;
import it.bamboo.battlepass.model.PassProgress;
import it.bamboo.battlepass.model.PlayerData;
import it.bamboo.core.storage.PlayerFiles;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.util.Map;
import java.util.UUID;

/**
 * One {@code playerdata/<uuid>.yml} per player. Caching, background saves on every change (a crash loses nothing that
 * was claimed) and offline edits are bbCore's {@link PlayerFiles}. Main thread only.
 * <pre>
 * passes:
 *   season-1:
 *     xp: 12500
 *     premium: true
 *     claimed-free: [1, 2, 3]
 *     claimed-premium: [1, 2]
 * </pre>
 */
public final class PlayerDataStore extends PlayerFiles<PlayerData> {

    public PlayerDataStore(BambooBattlepass plugin) {
        super(plugin, "playerdata");
    }

    @Override
    protected PlayerData create(UUID id) {
        return new PlayerData(id);
    }

    @Override
    protected PlayerData read(UUID id, YamlConfiguration yaml) {
        return parse(id, yaml);
    }

    @Override
    protected String write(PlayerData data) {
        return serialize(data);
    }

    // ------------------------------------------------------------------ format (static for tests)

    static PlayerData parse(UUID id, ConfigurationSection y) {
        PlayerData data = new PlayerData(id);
        ConfigurationSection passes = y.getConfigurationSection("passes");
        if (passes == null) return data;
        for (String passId : passes.getKeys(false)) {
            ConfigurationSection s = passes.getConfigurationSection(passId);
            if (s == null) continue;
            PassProgress p = new PassProgress();
            p.setXp(s.getLong("xp", 0));
            p.setPremium(s.getBoolean("premium", false));
            for (Lane lane : Lane.values()) {
                for (Integer level : s.getIntegerList("claimed-" + lane.key())) p.markClaimed(level, lane);
            }
            data.put(passId, p);
        }
        return data;
    }

    static String serialize(PlayerData data) {
        YamlConfiguration y = new YamlConfiguration();
        for (Map.Entry<String, PassProgress> e : data.all().entrySet()) {
            PassProgress p = e.getValue();
            if (p.isBlank()) continue;
            String base = "passes." + e.getKey();
            y.set(base + ".xp", p.xp());
            y.set(base + ".premium", p.premium());
            for (Lane lane : Lane.values()) y.set(base + ".claimed-" + lane.key(), p.claimed(lane).stream().sorted().toList());
        }
        return y.saveToString();
    }
}
