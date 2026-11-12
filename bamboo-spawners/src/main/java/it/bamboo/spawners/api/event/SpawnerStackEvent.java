package it.bamboo.spawners.api.event;

import it.bamboo.spawners.api.SpawnerInfo;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;


/** Fired before spawners are added to a stack. */
public final class SpawnerStackEvent extends SpawnerEvent {

    private static final HandlerList HANDLERS = new HandlerList();

    private final int added;

    public SpawnerStackEvent(SpawnerInfo spawner, Player player, int added) {
        super(spawner, player);
        this.added = added;
    }

    public int getAdded() {
        return added;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
