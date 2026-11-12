package it.bamboo.spawners.api.event;

import it.bamboo.spawners.api.SpawnerInfo;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;


/** Fired before a level upgrade or a feature purchase is charged. Cancelling aborts it (nothing is charged). */
public final class SpawnerUpgradeEvent extends SpawnerEvent {

    private static final HandlerList HANDLERS = new HandlerList();

    /** STORAGE = a storage upgrade tier (levels stay the same); FILTER = the loot filter feature. */
    public enum Type {LEVEL, VIRTUAL_STORAGE, CHEST_LINK, STORAGE, FILTER}

    private final Type type;
    private final int fromLevel;
    private final int toLevel;

    public SpawnerUpgradeEvent(SpawnerInfo spawner, Player player, Type type, int fromLevel, int toLevel) {
        super(spawner, player);
        this.type = type;
        this.fromLevel = fromLevel;
        this.toLevel = toLevel;
    }

    public Type getType() {
        return type;
    }

    public int getFromLevel() {
        return fromLevel;
    }

    /** Equals {@link #getFromLevel()} for feature purchases. */
    public int getToLevel() {
        return toLevel;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
