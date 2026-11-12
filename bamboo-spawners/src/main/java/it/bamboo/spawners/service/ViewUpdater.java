package it.bamboo.spawners.service;

import it.bamboo.core.BambooCore;
import it.bamboo.core.economy.Currency;
import it.bamboo.core.hologram.Hologram;
import it.bamboo.core.text.Text;
import it.bamboo.core.util.Numbers;
import it.bamboo.spawners.BambooSpawners;
import it.bamboo.spawners.config.SpawnersSettings;
import it.bamboo.spawners.gui.SpawnerView;
import it.bamboo.spawners.model.SpawnerData;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Keeps holograms and open spawner menus in sync with the data, at most once per second per spawner.
 * <p>
 * Why throttled: a virtual spawner can change every second; updating text displays and menus on each change would
 * cost packets and interrupt players clicking in the storage GUI.
 */
public final class ViewUpdater {

    private final BambooSpawners plugin;
    private final Set<SpawnerData> pending = new LinkedHashSet<>();
    private BukkitTask task;

    public ViewUpdater(BambooSpawners plugin) {
        this.plugin = plugin;
    }

    public void start() {
        stop();
        task = plugin.tasks().timer(this::flush, 20L, 20L);
    }

    public void stop() {
        if (task != null) task.cancel();
        task = null;
    }

    /** Schedules an update for the next flush (cheap; call it after any change). */
    public void request(SpawnerData d) {
        pending.add(d);
    }

    /** Updates hologram and menus right now (after player actions, for instant feedback). */
    public void now(SpawnerData d) {
        pending.remove(d);
        update(d);
    }

    private void flush() {
        if (pending.isEmpty()) return;
        List<SpawnerData> batch = new ArrayList<>(pending);
        pending.clear();
        for (SpawnerData d : batch) update(d);
    }

    private void update(SpawnerData d) {
        if (!plugin.registry().isLive(d)) {
            hide(d);
            return;
        }
        updateHologram(d);
        for (SpawnerView view : BambooCore.get().guis().openOfType(SpawnerView.class)) {
            if (view.data() == d) view.refreshView();
        }
    }

    // ------------------------------------------------------------------ holograms

    private boolean lookMode() {
        return plugin.settings().hologramMode == SpawnersSettings.HologramMode.LOOK;
    }

    /** Shows the hologram (chunk load, placement). In LOOK mode the look tracker creates holograms instead. */
    public void show(SpawnerData d) {
        if (lookMode()) {
            if (d.hologram() != null && !d.hologram().isDeleted()) d.hologram().setLines(lines(d));
            return;
        }
        ensure(d);
    }

    /**
     * The spawner's hologram, created if needed (hidden from everyone in LOOK mode until shown to a player).
     *
     * @return null if holograms are off or the chunk isn't loaded
     */
    public Hologram ensure(SpawnerData d) {
        if (!plugin.settings().hologramsEnabled || !d.pos().isLoaded()) return null;
        Hologram h = d.hologram();
        if (h != null && !h.isDeleted()) {
            h.setLines(lines(d));
            return h;
        }
        Location loc = hologramLocation(d);
        if (loc == null) return null;
        h = BambooCore.get().holograms().create(plugin, loc, lines(d), !lookMode());
        d.setHologram(h);
        return h;
    }

    public void hide(SpawnerData d) {
        Hologram h = d.hologram();
        if (h != null) h.delete();
        d.setHologram(null);
    }

    private void updateHologram(SpawnerData d) {
        if (!plugin.settings().hologramsEnabled) {
            hide(d);
            return;
        }
        if (d.hologram() != null && !d.hologram().isDeleted()) d.hologram().setLines(lines(d));
        else if (!lookMode()) show(d);
    }

    /** Re-creates every loaded hologram (after a settings change). */
    public void rebuildAll() {
        for (SpawnerData d : new ArrayList<>(plugin.registry().all())) {
            hide(d);
            if (d.pos().isLoaded()) show(d);
        }
    }

    private Location hologramLocation(SpawnerData d) {
        World w = d.pos().bukkitWorld();
        if (w == null) return null;
        return new Location(w, d.pos().x() + 0.5, d.pos().y() + plugin.settings().hologramHeight, d.pos().z() + 0.5);
    }

    private List<String> lines(SpawnerData d) {
        int max = plugin.upgrades().track(d.type()).maxLevel();
        Currency currency = d.hasVirtualStorage() ? sellCurrency() : null;
        Object[] ph = {
                "type", plugin.names().entity(d.type()),
                "level", Math.min(d.level(), max),
                "max_level", max,
                "stack", d.stack(),
                "storage_used", d.storage().usedSlots(),
                "storage_max", d.storage().capacity(),
                "xp", Numbers.compact(d.storage().xp()),
                "value", currency == null ? "-" : formatValue(currency, plugin.sellService().storedValue(d))
        };
        List<String> out = new ArrayList<>(Text.applyLines(plugin.settings().hologramLines, ph));
        if (d.hasVirtualStorage()) {
            out.addAll(Text.applyLines(plugin.settings().hologramVirtualLines, ph));
            if (currency != null) out.addAll(Text.applyLines(plugin.settings().hologramValueLines, ph));
        }
        return out;
    }

    /** The currency stored loot sells for, or null while selling is off or that currency can't be used. */
    private Currency sellCurrency() {
        if (!plugin.sell().enabled()) return null;
        Currency c = BambooCore.get().currencies().get(plugin.sell().currency());
        return c != null && c.isAvailable() ? c : null;
    }

    /** Rounded down for whole-number currencies, like the actual payout. */
    private static String formatValue(Currency c, double value) {
        return c.format(c.isWholeNumber() ? Math.floor(value) : value);
    }
}
