package it.bamboo.core.scheduler;

import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

/**
 * Scheduler shortcuts bound to one plugin.
 * Every method is a no-op returning {@code null} once the plugin is disabled, instead of throwing
 * {@code IllegalPluginAccessException} from a late callback.
 */
public final class Tasks {

    private final Plugin plugin;

    public Tasks(Plugin plugin) {
        this.plugin = plugin;
    }

    public BukkitTask sync(Runnable task) {
        if (!plugin.isEnabled()) return null;
        return Bukkit.getScheduler().runTask(plugin, task);
    }

    /** Runs now if already on the main thread, otherwise on the next tick. */
    public void syncNowOrLater(Runnable task) {
        if (Bukkit.isPrimaryThread()) task.run();
        else sync(task);
    }

    public BukkitTask later(Runnable task, long delayTicks) {
        if (!plugin.isEnabled()) return null;
        return Bukkit.getScheduler().runTaskLater(plugin, task, Math.max(0, delayTicks));
    }

    public BukkitTask timer(Runnable task, long delayTicks, long periodTicks) {
        if (!plugin.isEnabled()) return null;
        return Bukkit.getScheduler().runTaskTimer(plugin, task, Math.max(0, delayTicks), Math.max(1, periodTicks));
    }

    public BukkitTask async(Runnable task) {
        if (!plugin.isEnabled()) return null;
        return Bukkit.getScheduler().runTaskAsynchronously(plugin, task);
    }

    public Plugin plugin() {
        return plugin;
    }
}
