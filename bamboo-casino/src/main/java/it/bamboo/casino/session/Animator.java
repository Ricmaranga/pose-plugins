package it.bamboo.casino.session;

import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;

/**
 * One repeating task drives every running animation on the server (instead of one task per menu). It only runs
 * while something is animating. Main thread only.
 */
public final class Animator {

    private final Plugin plugin;
    private final List<Tickable> running = new ArrayList<>();
    private BukkitTask task;

    public Animator(Plugin plugin) {
        this.plugin = plugin;
    }

    public void play(Tickable t) {
        if (running.contains(t)) return;
        running.add(t);
        if (task == null && plugin.isEnabled()) task = plugin.getServer().getScheduler().runTaskTimer(plugin, this::tickAll, 1L, 1L);
    }

    public void stop(Tickable t) {
        running.remove(t);
    }

    private void tickAll() {
        for (Tickable t : new ArrayList<>(running)) {
            boolean keep;
            try {
                keep = t.tick();
            } catch (RuntimeException e) {
                plugin.getLogger().log(Level.SEVERE, "Casino animation failed; finishing the round right away", e);
                keep = false;
                safeFinish(t);
            }
            if (!keep) running.remove(t);
        }
        if (running.isEmpty() && task != null) {
            task.cancel();
            task = null;
        }
    }

    private void safeFinish(Tickable t) {
        try {
            t.finish();
        } catch (RuntimeException e) {
            plugin.getLogger().log(Level.SEVERE, "Could not finish a casino round", e);
        }
    }

    /** Plugin disabling: everything jumps to its end (and pays). */
    public void finishAll() {
        List<Tickable> copy = new ArrayList<>(running);
        running.clear();
        for (Tickable t : copy) safeFinish(t);
        if (task != null) {
            task.cancel();
            task = null;
        }
    }
}
