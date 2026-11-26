package it.bamboo.minions.service;

import it.bamboo.minions.BambooMinions;
import it.bamboo.minions.model.Minion;
import it.bamboo.minions.model.Production;
import org.bukkit.scheduler.BukkitTask;

/**
 * Once a second: every loaded minion farms the second that passed and shows its harvests. Every 15 seconds the fields
 * are looked at again (blocks changed by explosions, pistons, WorldEdit...). Also the autosave and the auto-sell payouts.
 */
public final class MinionTicker {

    private static final int RESCAN_SECONDS = 15;
    /** Harvests shown at once: after a lag spike a minion doesn't flail through a dozen crops. */
    private static final int MAX_SHOWN = 2;

    private final BambooMinions plugin;
    private BukkitTask task;
    private long seconds;

    public MinionTicker(BambooMinions plugin) {
        this.plugin = plugin;
    }

    public void start() {
        stop();
        task = plugin.tasks().timer(this::tick, 20L, 20L);
    }

    public void stop() {
        if (task != null) task.cancel();
        task = null;
    }

    private void tick() {
        seconds++;
        MinionService service = plugin.service();
        boolean rescan = seconds % RESCAN_SECONDS == 0;
        for (Minion m : plugin.registry().active()) {
            MinionView view = service.view(m);
            if (view == null) continue;
            if (!view.isValid()) view.respawnStand();
            Production.Status before = service.status(m);
            if (rescan) view.rescan();
            Production.Result r = service.advance(m, false);
            for (int i = 0; i < Math.min(r.harvests(), MAX_SHOWN); i++) {
                int delay = i * 6;
                if (delay == 0) view.harvest(service.rng());
                else plugin.tasks().later(() -> view.harvest(service.rng()), delay);
            }
            if (r.harvests() > 0 || r.sold() > 0 || r.status() != before) service.changed(m);
        }
        if (seconds % plugin.settings().autosaveSeconds() == 0) service.flush(false, false);
        if (seconds % (plugin.settings().payoutMinutes() * 60L) == 0) service.payOnline();
    }
}
