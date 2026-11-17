package it.bamboo.battlepass.listener;

import it.bamboo.battlepass.BambooBattlepass;
import it.bamboo.battlepass.command.BattlepassCommand;
import it.bamboo.battlepass.model.Pass;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.time.Instant;
import java.util.UUID;

/** Join reminder for unclaimed rewards; releases cached data on quit (it was saved on every change). */
public final class PlayerListener implements Listener {

    private static final long REMINDER_DELAY_TICKS = 60L;

    private final BambooBattlepass plugin;

    public PlayerListener(BambooBattlepass plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        if (!plugin.settings().joinReminder()) return;
        UUID id = event.getPlayer().getUniqueId();
        plugin.tasks().later(() -> {
            Player player = plugin.getServer().getPlayer(id);
            if (player == null || !player.hasPermission(BattlepassCommand.USE)) return;
            for (Pass pass : plugin.passes().visible(Instant.now())) {
                int count = plugin.rewards().claimable(player, pass).size();
                if (count > 0) plugin.messages().send(player, "join-reminder", "count", count, "pass", pass.name());
            }
        }, REMINDER_DELAY_TICKS);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        plugin.players().release(id);
        plugin.playtime().forget(id);
    }
}
