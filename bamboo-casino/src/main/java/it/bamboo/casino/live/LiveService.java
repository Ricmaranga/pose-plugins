package it.bamboo.casino.live;

import it.bamboo.casino.BambooCasino;
import it.bamboo.casino.Game;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.logging.Level;

/** The live tables: one shared wheel and one shared rocket for the whole server. */
public final class LiveService {

    private final BambooCasino plugin;
    private final LiveWheel wheel;
    private final LiveCrash crash;

    public LiveService(BambooCasino plugin) {
        this.plugin = plugin;
        this.wheel = new LiveWheel(plugin);
        this.crash = new LiveCrash(plugin);
    }

    public LiveWheel wheel() {
        return wheel;
    }

    public LiveCrash crash() {
        return crash;
    }

    /** The live table of {@code game}, or null for games that are never shared. */
    public LiveTable table(Game game) {
        return switch (game) {
            case WHEEL -> wheel;
            case CRASH -> crash;
            default -> null;
        };
    }

    public List<LiveTable> tables() {
        return List.of(wheel, crash);
    }

    /** True when opening {@code game} should show its shared table instead of a solo one. */
    public boolean opensLive(Game game) {
        LiveTable t = table(game);
        return t != null && t.isOpen();
    }

    public void quit(UUID player) {
        for (LiveTable t : tables()) t.quit(player);
    }

    /** Plugin disabling: bets waiting for a round are refunded, rounds being played pay now. */
    public void shutdown() {
        for (LiveTable t : new ArrayList<>(tables())) {
            try {
                t.finish();
            } catch (RuntimeException e) {
                plugin.getLogger().log(Level.SEVERE, "Could not end the live " + t.game().id() + " round", e);
            }
        }
    }
}
