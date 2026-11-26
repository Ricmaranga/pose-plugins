package it.bamboo.spawners.service;

import it.bamboo.core.BambooCore;
import it.bamboo.core.economy.Currency;
import it.bamboo.core.hologram.OwnedHologram;
import it.bamboo.core.text.Text;
import it.bamboo.core.util.Numbers;
import it.bamboo.spawners.BambooSpawners;
import it.bamboo.spawners.config.SpawnersSettings;
import it.bamboo.spawners.gui.SpawnerView;
import it.bamboo.spawners.model.SpawnerData;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.UUID;
import java.util.Objects;
import java.util.Map;
import java.util.HashMap;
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

    private final Map<UUID, String> ownerNames = new HashMap<>();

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
            if (d.hologram() != null && !d.hologram().isDeleted()) d.hologram().setLines(lines(d, false), lines(d, true));
            return;
        }
        ensure(d);
    }

    /**
     * The spawner's hologram, created if needed (hidden from everyone in LOOK mode until shown to a player). Its owner
     * reads {@code holograms.lines}; everyone else also {@code others-lines} (whose spawner it is).
     *
     * @return null if holograms are off or the chunk isn't loaded
     */
    public OwnedHologram ensure(SpawnerData d) {
        if (!plugin.settings().hologramsEnabled || !d.pos().isLoaded()) return null;
        OwnedHologram h = d.hologram();
        if (h != null && !h.isDeleted() && Objects.equals(h.owner(), d.owner())) {
            h.setLines(lines(d, false), lines(d, true));
            return h;
        }
        if (h != null) h.delete(); // made for another owner
        Location loc = hologramLocation(d);
        if (loc == null) return null;
        h = BambooCore.get().holograms().createOwned(plugin, loc, d.owner(), lines(d, false), lines(d, true), !lookMode());
        d.setHologram(h);
        return h;
    }

    public void hide(SpawnerData d) {
        OwnedHologram h = d.hologram();
        if (h != null) h.delete();
        d.setHologram(null);
    }

    private void updateHologram(SpawnerData d) {
        if (!plugin.settings().hologramsEnabled) {
            hide(d);
            return;
        }
        if (d.hologram() != null && !d.hologram().isDeleted() && Objects.equals(d.hologram().owner(), d.owner())) {
            d.hologram().setLines(lines(d, false), lines(d, true));
        } else if (!lookMode() || d.hologram() != null) {
            ensure(d); // new, or its owner changed
        }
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

    /** {@code forOthers}: the version everyone but the owner reads, with {@code others-lines} (unowned spawners: none). */
    private List<String> lines(SpawnerData d, boolean forOthers) {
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
                "value", currency == null ? "-" : formatValue(currency, plugin.sellService().storedValue(d)),
                "owner", d.owner() == null ? "-" : ownerName(d.owner())
        };
        List<String> out = new ArrayList<>(Text.applyLines(plugin.settings().hologramLines, ph));
        if (d.hasVirtualStorage()) {
            out.addAll(Text.applyLines(plugin.settings().hologramVirtualLines, ph));
            if (currency != null) out.addAll(Text.applyLines(plugin.settings().hologramValueLines, ph));
        }
        if (forOthers && d.owner() != null) out.addAll(Text.applyLines(plugin.settings().hologramOthersLines, ph));
        return out;
    }

    /** The owner's name (remembered once known; names hardly ever change). */
    private String ownerName(UUID owner) {
        String name = ownerNames.get(owner);
        if (name != null) return name;
        name = Bukkit.getOfflinePlayer(owner).getName();
        if (name == null) return "?";
        ownerNames.put(owner, name);
        return name;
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
