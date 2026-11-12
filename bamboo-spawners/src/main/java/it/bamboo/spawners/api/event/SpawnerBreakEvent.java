package it.bamboo.spawners.api.event;

import it.bamboo.spawners.api.SpawnerInfo;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;


/** Fired before a spawner (or one spawner of a stack) is broken by a player. Cancelling keeps the block. */
public final class SpawnerBreakEvent extends SpawnerEvent {

    private static final HandlerList HANDLERS = new HandlerList();

    private final int amount;

    public SpawnerBreakEvent(SpawnerInfo spawner, Player player, int amount) {
        super(spawner, player);
        this.amount = amount;
    }

    /** How many spawners of the stack are being removed. */
    public int getAmount() {
        return amount;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
