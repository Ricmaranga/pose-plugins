package it.bamboo.spawners;

import it.bamboo.spawners.api.SpawnerInfo;
import it.bamboo.spawners.api.SpawnersAPI;
import it.bamboo.spawners.model.SpawnerData;
import it.bamboo.spawners.service.UnlockRules;
import org.bukkit.block.Block;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** {@link SpawnersAPI} implementation registered in Bukkit's ServicesManager. */
final class ApiImpl implements SpawnersAPI {

    private final BambooSpawners plugin;

    ApiImpl(BambooSpawners plugin) {
        this.plugin = plugin;
    }

    private SpawnerInfo info(SpawnerData d) {
        return SpawnerInfo.of(d, plugin.upgrades().track(d.type()).maxLevel());
    }

    @Override
    public Optional<SpawnerInfo> getSpawner(Block block) {
        SpawnerData d = plugin.registry().get(block);
        return d == null ? Optional.empty() : Optional.of(info(d));
    }

    @Override
    public List<SpawnerInfo> getSpawners(UUID owner) {
        List<SpawnerInfo> out = new ArrayList<>();
        for (SpawnerData d : plugin.registry().ownedBy(owner)) out.add(info(d));
        return out;
    }

    @Override
    public ItemStack createSpawnerItem(EntityType type, int level, int amount) {
        return plugin.items().create(type, level, amount);
    }

    @Override
    public int getMaxLevel(EntityType type) {
        return plugin.upgrades().track(type).maxLevel();
    }

    @Override
    public int getLimit(Player player) {
        return plugin.limits().limit(player);
    }

    @Override
    public int getCount(UUID owner) {
        return plugin.registry().countOwned(owner, plugin.settings().countStacked);
    }

    @Override
    public boolean hasUnlock(UUID player, String unlockId) {
        return plugin.unlocks().has(player, unlockId);
    }

    @Override
    public void grantUnlock(UUID player, String unlockId, int amount) {
        plugin.unlocks().grant(player, unlockId, UnlockRules.scopeOf(plugin, unlockId), amount);
    }
}
