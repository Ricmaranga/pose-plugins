package it.bamboo.spawners.api;

import org.bukkit.block.Block;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Public API, registered in Bukkit's ServicesManager:
 * <pre>
 * SpawnersAPI api = Bukkit.getServicesManager().load(SpawnersAPI.class);
 * </pre>
 * Plugins can also listen to the events in {@code it.bamboo.spawners.api.event}. All methods: main thread only.
 */
public interface SpawnersAPI {

    Optional<SpawnerInfo> getSpawner(Block block);

    List<SpawnerInfo> getSpawners(UUID owner);

    /** A spawner item exactly like the ones the shop gives. */
    ItemStack createSpawnerItem(EntityType type, int level, int amount);

    int getMaxLevel(EntityType type);

    int getLimit(Player player);

    int getCount(UUID owner);

    boolean hasUnlock(UUID player, String unlockId);

    /** Same as {@code /spawners unlock}: permanent or +amount credits depending on the rule's unlock scope. */
    void grantUnlock(UUID player, String unlockId, int amount);
}
