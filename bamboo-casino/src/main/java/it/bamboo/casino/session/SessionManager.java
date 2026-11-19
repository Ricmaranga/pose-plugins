package it.bamboo.casino.session;

import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;

/**
 * The round each player has in progress (money taken, not settled yet). One at a time per player, so two menus can
 * never play with the same balance at once. Main thread only.
 */
public final class SessionManager {

    /** A round in progress; implemented by the game menus. */
    public interface Round {
        /** Shows the round again (e.g. a blackjack hand waiting for a decision). */
        void reopen();

        /** Ends the round now with the most neutral choice (stand, cash out, skip the animation) and settles it. */
        void endNow();

        /** Player-facing table name, e.g. "Blackjack". */
        String tableName();
    }

    private final Plugin plugin;
    private final Map<UUID, Round> active = new HashMap<>();

    public SessionManager(Plugin plugin) {
        this.plugin = plugin;
    }

    public void begin(Player player, Round round) {
        active.put(player.getUniqueId(), round);
    }

    public void end(UUID player, Round round) {
        active.remove(player, round);
    }

    public Round get(Player player) {
        return active.get(player.getUniqueId());
    }

    /** True if the player has a round running somewhere other than {@code here}. */
    public boolean busyElsewhere(Player player, Round here) {
        Round r = active.get(player.getUniqueId());
        return r != null && r != here;
    }

    /** Reopens the player's running round. @return false if there is none */
    public boolean resume(Player player) {
        Round r = active.get(player.getUniqueId());
        if (r == null) return false;
        r.reopen();
        return true;
    }

    /** Player left: their round ends now. */
    public void quit(UUID player) {
        Round r = active.remove(player);
        if (r != null) safeEnd(r);
    }

    /** Plugin disabling: every round ends now and is paid. */
    public void endAll() {
        for (Round r : new ArrayList<>(active.values())) safeEnd(r);
        active.clear();
    }

    private void safeEnd(Round r) {
        try {
            r.endNow();
        } catch (RuntimeException e) {
            plugin.getLogger().log(Level.SEVERE, "Could not end a " + r.tableName() + " round", e);
        }
    }
}
