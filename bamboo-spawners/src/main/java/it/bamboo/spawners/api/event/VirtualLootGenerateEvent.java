package it.bamboo.spawners.api.event;

import it.bamboo.spawners.api.SpawnerInfo;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.Material;

import java.util.Map;

/** Fired when a virtual-storage spawner produces loot. The loot map and XP can be changed; cancelling discards this roll. */
public final class VirtualLootGenerateEvent extends SpawnerEvent {

    private static final HandlerList HANDLERS = new HandlerList();

    private final Map<Material, Long> loot;
    private long xp;

    public VirtualLootGenerateEvent(SpawnerInfo spawner, Player player, Map<Material, Long> loot, long xp) {
        super(spawner, player);
        this.loot = loot;
        this.xp = xp;
    }

    /** Mutable: add, remove or change amounts. */
    public Map<Material, Long> getLoot() {
        return loot;
    }

    public long getXp() {
        return xp;
    }

    public void setXp(long xp) {
        this.xp = Math.max(0, xp);
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
