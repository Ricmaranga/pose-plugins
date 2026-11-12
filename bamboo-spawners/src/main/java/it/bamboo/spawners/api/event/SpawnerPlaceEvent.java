package it.bamboo.spawners.api.event;

import it.bamboo.spawners.api.SpawnerInfo;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;


/** Fired before a spawner is registered on placement. Cancelling it cancels the placement. */
public final class SpawnerPlaceEvent extends SpawnerEvent {

    private static final HandlerList HANDLERS = new HandlerList();

    public SpawnerPlaceEvent(SpawnerInfo spawner, Player player) {
        super(spawner, player);
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
