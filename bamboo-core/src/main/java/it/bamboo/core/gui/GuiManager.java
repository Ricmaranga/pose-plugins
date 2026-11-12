package it.bamboo.core.gui;

import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tracks which Bamboo GUI each player has open.
 * <p>
 * The listener uses this map instead of {@code Inventory#getHolder()} because, on Spigot, calling getHolder()
 * on a chest inventory creates a full block-state snapshot on every click.
 */
public final class GuiManager {

    private static int dispatchDepth;

    private final Map<UUID, BambooGui<?>> open = new ConcurrentHashMap<>();
    private final Map<UUID, Long> lastClick = new ConcurrentHashMap<>();
    private volatile long clickCooldownMs;

    public GuiManager(long clickCooldownMs) {
        this.clickCooldownMs = clickCooldownMs;
    }

    public void setClickCooldownMs(long ms) {
        this.clickCooldownMs = Math.max(0, ms);
    }

    void track(Player player, BambooGui<?> gui) {
        open.put(player.getUniqueId(), gui);
    }

    void untrack(UUID player, BambooGui<?> gui) {
        open.remove(player, gui);
    }

    void forget(UUID player) {
        open.remove(player);
        lastClick.remove(player);
    }

    /** @return the Bamboo GUI the player has open, or null. */
    public BambooGui<?> get(Player player) {
        return open.get(player.getUniqueId());
    }

    /** True if the click should be ignored because the player is clicking faster than the cooldown (anti macro). */
    boolean isSpam(UUID player) {
        if (clickCooldownMs <= 0) return false;
        long now = System.currentTimeMillis();
        Long last = lastClick.put(player, now);
        return last != null && now - last < clickCooldownMs;
    }

    /** Closes every open GUI owned by {@code plugin} (called before that plugin disables). */
    public void closeAll(Plugin plugin) {
        List<BambooGui<?>> copy = new ArrayList<>(open.values());
        for (BambooGui<?> gui : copy) {
            if (gui.getPlugin().equals(plugin)) {
                open.remove(gui.getViewer().getUniqueId(), gui);
                if (gui.getViewer().isOnline()) gui.getViewer().closeInventory();
            }
        }
    }

    /** Closes every open Bamboo GUI (BambooCore shutdown). */
    public void closeAll() {
        List<BambooGui<?>> copy = new ArrayList<>(open.values());
        open.clear();
        for (BambooGui<?> gui : copy) {
            if (gui.getViewer().isOnline()) gui.getViewer().closeInventory();
        }
    }

    /** All open GUIs of a given class or interface (e.g. to refresh every viewer of one spawner). */
    public <T> List<T> openOfType(Class<T> type) {
        List<T> out = new ArrayList<>();
        for (BambooGui<?> gui : open.values()) if (type.isInstance(gui)) out.add(type.cast(gui));
        return out;
    }

    // ---- dispatch flag: true while a GUI click handler runs (main thread only)

    static void enterDispatch() {
        dispatchDepth++;
    }

    static void exitDispatch() {
        dispatchDepth = Math.max(0, dispatchDepth - 1);
    }

    static boolean isDispatching() {
        return dispatchDepth > 0;
    }
}
