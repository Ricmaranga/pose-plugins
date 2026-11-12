package it.bamboo.spawners.api.event;

import it.bamboo.spawners.api.SpawnerInfo;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;


/** Fired before a shop purchase is charged. {@code getSpawner()} describes the item (its position is the player's). */
public final class SpawnerPurchaseEvent extends SpawnerEvent {

    private static final HandlerList HANDLERS = new HandlerList();

    private final String entryId;
    private final int quantity;

    public SpawnerPurchaseEvent(SpawnerInfo spawner, Player player, String entryId, int quantity) {
        super(spawner, player);
        this.entryId = entryId;
        this.quantity = quantity;
    }

    public String getEntryId() {
        return entryId;
    }

    public int getQuantity() {
        return quantity;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
