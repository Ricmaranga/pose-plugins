package it.bamboo.spawners.api;

import it.bamboo.core.util.BlockPos;
import it.bamboo.spawners.model.SpawnerData;
import org.bukkit.entity.EntityType;

import java.util.UUID;

/** Read-only snapshot of a spawner for other plugins (safe to keep; it never changes). */
public record SpawnerInfo(BlockPos pos, EntityType type, int level, int maxLevel, int stack, UUID owner,
                          boolean virtualStorage, boolean chestLink) {

    public static SpawnerInfo of(SpawnerData d, int maxLevel) {
        return new SpawnerInfo(d.pos(), d.type(), Math.min(d.level(), maxLevel), maxLevel, d.stack(), d.owner(),
                d.hasVirtualStorage(), d.hasChestLink());
    }
}
