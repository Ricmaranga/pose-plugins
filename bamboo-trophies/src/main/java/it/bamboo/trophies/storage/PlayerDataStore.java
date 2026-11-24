package it.bamboo.trophies.storage;

import it.bamboo.core.storage.PlayerFiles;
import it.bamboo.trophies.BambooTrophies;
import it.bamboo.trophies.model.PlayerTrophyData;
import org.bukkit.configuration.file.YamlConfiguration;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;

/**
 * One {@code playerdata/<uuid>.yml} per player (the Trophies 2.x format); caching and saving are bbCore's
 * {@link PlayerFiles}. Main thread only.
 */
public final class PlayerDataStore extends PlayerFiles<PlayerTrophyData> {

    public PlayerDataStore(BambooTrophies plugin) {
        super(plugin, "playerdata");
    }

    /** Wipes everything a player unlocked and placed. */
    public void purge(UUID id) {
        edit(id, PlayerTrophyData::clear);
    }

    @Override
    protected PlayerTrophyData create(UUID id) {
        return new PlayerTrophyData(id);
    }

    @Override
    protected PlayerTrophyData read(UUID id, YamlConfiguration y) {
        return new PlayerTrophyData(id, new HashSet<>(y.getStringList("unlocked")), new HashSet<>(y.getStringList("placed")));
    }

    @Override
    protected String write(PlayerTrophyData data) {
        YamlConfiguration y = new YamlConfiguration();
        List<String> unlocked = new ArrayList<>(data.unlocked());
        List<String> placed = new ArrayList<>(data.placed());
        unlocked.sort(null);
        placed.sort(null);
        y.set("unlocked", unlocked);
        y.set("placed", placed);
        return y.saveToString();
    }
}
