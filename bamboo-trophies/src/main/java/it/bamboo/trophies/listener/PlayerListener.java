package it.bamboo.trophies.listener;

import it.bamboo.trophies.BambooTrophies;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

/** Releases a player's cached trophy data when they leave (it was already saved on every change). */
public final class PlayerListener implements Listener {

    private final BambooTrophies plugin;

    public PlayerListener(BambooTrophies plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        plugin.players().release(event.getPlayer().getUniqueId());
    }
}
