package it.bamboo.spawners.api.event;

import it.bamboo.spawners.api.SpawnerInfo;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;

/** Base of all BambooSpawners events. {@code player} may be null (console, explosions, automation). */
public abstract class SpawnerEvent extends Event implements Cancellable {

    private final SpawnerInfo spawner;
    private final Player player;
    private boolean cancelled;

    protected SpawnerEvent(SpawnerInfo spawner, Player player) {
        this.spawner = spawner;
        this.player = player;
    }

    public SpawnerInfo getSpawner() {
        return spawner;
    }

    public Player getPlayer() {
        return player;
    }

    @Override
    public boolean isCancelled() {
        return cancelled;
    }

    @Override
    public void setCancelled(boolean cancel) {
        this.cancelled = cancel;
    }
}
