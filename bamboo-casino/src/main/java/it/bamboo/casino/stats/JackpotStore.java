package it.bamboo.casino.stats;

import it.bamboo.core.BambooCore;
import it.bamboo.core.storage.AsyncWriter;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * {@code jackpots.yml}: the progressive jackpot pool of each slot machine. Changes on every spin, so it is written at
 * most every few seconds (and on shutdown) instead of after each change. Main thread only.
 */
public final class JackpotStore {

    private static final long FLUSH_TICKS = 100L;

    private final JavaPlugin plugin;
    private final File file;
    private final Map<String, Double> pools = new LinkedHashMap<>();
    private boolean dirty;

    public JackpotStore(JavaPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "jackpots.yml");
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        var s = y.getConfigurationSection("pools");
        if (s != null) for (String k : s.getKeys(false)) pools.put(k, Math.max(0, s.getDouble(k)));
    }

    /** Starts the periodic write. */
    public void start(it.bamboo.core.scheduler.Tasks tasks) {
        tasks.timer(this::flush, FLUSH_TICKS, FLUSH_TICKS);
    }

    /** Current pool; a machine that never had one starts at its seed. */
    public double pool(String machine, double seed) {
        return pools.computeIfAbsent(machine, k -> seed);
    }

    public void add(String machine, double seed, double amount) {
        if (amount <= 0) return;
        pools.put(machine, pool(machine, seed) + amount);
        dirty = true;
    }

    /** Pays out the pool: returns it and restarts the machine at its seed. */
    public double take(String machine, double seed) {
        double won = pool(machine, seed);
        pools.put(machine, seed);
        dirty = true;
        flush();
        return won;
    }

    public void set(String machine, double amount) {
        pools.put(machine, Math.max(0, amount));
        dirty = true;
        flush();
    }

    private String serialize() {
        YamlConfiguration y = new YamlConfiguration();
        for (Map.Entry<String, Double> e : pools.entrySet()) y.set("pools." + e.getKey(), Math.floor(e.getValue() * 100) / 100);
        return y.saveToString();
    }

    private void flush() {
        if (!dirty) return;
        dirty = false;
        BambooCore core = BambooCore.getOrNull();
        if (core != null && core.isEnabled()) core.writer().write(file, serialize());
        else saveNow();
    }

    public void saveNow() {
        dirty = false;
        AsyncWriter.writeNow(file, serialize(), plugin.getLogger());
    }
}
