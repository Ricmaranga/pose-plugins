package it.bamboo.battlepass.service;

import it.bamboo.battlepass.BambooBattlepass;
import it.bamboo.battlepass.config.BattlepassSettings;
import it.bamboo.battlepass.model.Pass;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Playtime XP: once a minute every online player with {@code bbbattlepass.earn.playtime} gets one minute counted;
 * every {@code every-minutes} counted minutes they get {@code amount} XP in each active pass.
 * <p>
 * With {@code require-movement}, a minute only counts if the player turned their head since the last check.
 * Water and minecart AFK pools move the player but never the camera, so they earn nothing.
 */
public final class PlaytimeTracker {

    public static final String PERMISSION = "bbbattlepass.earn.playtime";
    private static final long MINUTE_TICKS = 20L * 60;

    private final BambooBattlepass plugin;
    private final Map<UUID, Integer> minutes = new HashMap<>();
    private final Map<UUID, Long> lastLook = new HashMap<>();
    private BukkitTask task;

    public PlaytimeTracker(BambooBattlepass plugin) {
        this.plugin = plugin;
    }

    public void start() {
        stop();
        task = plugin.tasks().timer(this::tick, MINUTE_TICKS, MINUTE_TICKS);
    }

    public void stop() {
        if (task != null) task.cancel();
        task = null;
    }

    public void forget(UUID id) {
        minutes.remove(id);
        lastLook.remove(id);
    }

    private void tick() {
        BattlepassSettings s = plugin.settings();
        if (!s.playtimeEnabled()) return;
        List<Pass> active = plugin.passes().active(Instant.now());
        if (active.isEmpty()) return;
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (!player.hasPermission(PERMISSION)) continue;
            UUID id = player.getUniqueId();
            if (s.playtimeRequireMovement()) {
                long look = look(player.getLocation());
                Long before = lastLook.put(id, look);
                if (before != null && before == look) continue;
            }
            int counted = minutes.merge(id, 1, Integer::sum);
            if (counted < s.playtimeMinutes()) continue;
            minutes.put(id, 0);
            for (Pass pass : active) plugin.progress().addXp(id, pass, s.playtimeXp());
            plugin.messages().send(player, "xp.playtime", "xp", ProgressService.format(s.playtimeXp()),
                    "minutes", s.playtimeMinutes());
        }
    }

    /** Camera direction as one number: changes whenever the player moves the mouse. */
    private static long look(Location l) {
        return ((long) Float.floatToIntBits(l.getYaw()) << 32) | (Float.floatToIntBits(l.getPitch()) & 0xFFFFFFFFL);
    }
}
