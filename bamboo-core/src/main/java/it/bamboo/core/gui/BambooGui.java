package it.bamboo.core.gui;

import it.bamboo.core.BambooCore;
import it.bamboo.core.text.Text;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;
import java.util.logging.Level;

/**
 * Base class for every Bamboo GUI (successor of Trophies' {@code BaseGui}).
 * <p>
 * Safety rules enforced by BambooCore's {@link GuiListener}, so subclasses don't have to think about them:
 * <ul>
 *     <li>Every click and drag touching the GUI is cancelled. Items can never be taken out or put in.</li>
 *     <li>Clicks in the player's own inventory are cancelled too, unless {@link #allowPlayerInventoryClicks()}.</li>
 *     <li>{@link #open()} and {@link #close()} called from inside a click handler are deferred to the next tick,
 *     as the Bukkit docs require.</li>
 *     <li>When the owning plugin disables, its open GUIs are closed first.</li>
 * </ul>
 *
 * @param <P> the owning plugin type, so subclasses can call plugin-specific getters without casting
 */
public abstract class BambooGui<P extends Plugin> implements InventoryHolder {

    protected final P plugin;
    protected final Player viewer;
    protected final Inventory inventory;
    protected final Map<Integer, GuiButton> buttons = new HashMap<>();
    private boolean aborted;
    private String abortMessage;

    protected BambooGui(P plugin, Player viewer, String title, int rows) {
        this.plugin = plugin;
        this.viewer = viewer;
        int r = Math.max(1, Math.min(6, rows));
        this.inventory = Bukkit.createInventory(this, r * 9, Text.color(title));
    }

    /** Fill {@link #inventory} with buttons. Called on every open and refresh. */
    protected abstract void build();

    // ------------------------------------------------------------------ building helpers

    protected final void setButton(GuiButton button) {
        int slot = button.getSlot();
        if (slot < 0 || slot >= inventory.getSize()) {
            plugin.getLogger().warning(getClass().getSimpleName() + ": slot " + slot + " is outside the GUI (size " + inventory.getSize() + "); button skipped.");
            return;
        }
        buttons.put(slot, button);
        inventory.setItem(slot, button.getItemStack());
    }

    /** Fills every slot without a button with the filler's item (no action). */
    protected final void fillEmpty(GuiButton filler) {
        fillEmpty(filler.getItemStack());
    }

    protected final void fillEmpty(ItemStack filler) {
        for (int i = 0; i < inventory.getSize(); i++) {
            if (!buttons.containsKey(i)) inventory.setItem(i, filler);
        }
    }

    /** Call from {@link #build()} to stop the GUI from opening (e.g. the edited object no longer exists). */
    protected final void abort(String messageOrNull) {
        this.aborted = true;
        this.abortMessage = messageOrNull;
    }

    // ------------------------------------------------------------------ lifecycle

    /** Builds and opens the GUI. Safe to call from click handlers (deferred one tick automatically). */
    public void open() {
        if (GuiManager.isDispatching()) {
            Bukkit.getScheduler().runTask(plugin, this::open);
            return;
        }
        if (!viewer.isOnline() || !plugin.isEnabled()) return;
        buttons.clear();
        inventory.clear();
        aborted = false;
        abortMessage = null;
        try {
            build();
        } catch (RuntimeException e) {
            plugin.getLogger().log(Level.SEVERE, "Error building " + getClass().getSimpleName(), e);
            return;
        }
        if (aborted) {
            if (abortMessage != null && !abortMessage.isEmpty()) viewer.sendMessage(Text.color(abortMessage));
            return;
        }
        if (viewer.openInventory(inventory) != null) {
            BambooCore.get().guis().track(viewer, this);
        }
    }

    /** Rebuilds the contents in place (same inventory, no flicker). */
    public void refresh() {
        buttons.clear();
        inventory.clear();
        aborted = false;
        try {
            build();
        } catch (RuntimeException e) {
            plugin.getLogger().log(Level.SEVERE, "Error refreshing " + getClass().getSimpleName(), e);
        }
        if (aborted) close();
    }

    /** Opens another GUI on the next tick (the safe way to change menus from a click). */
    public void navigate(Supplier<? extends BambooGui<?>> next) {
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (viewer.isOnline()) next.get().open();
        });
    }

    /** Closes the GUI (deferred if called from a click handler). */
    public void close() {
        if (GuiManager.isDispatching()) {
            Bukkit.getScheduler().runTask(plugin, () -> closeIfStillOpen());
            return;
        }
        closeIfStillOpen();
    }

    private void closeIfStillOpen() {
        if (viewer.isOnline() && viewer.getOpenInventory().getTopInventory() == inventory) viewer.closeInventory();
    }

    // ------------------------------------------------------------------ hooks

    /**
     * Return true to let the viewer click in their own inventory while this GUI is open.
     * Moving items into the GUI (shift-click, double-click collect) is still blocked.
     */
    protected boolean allowPlayerInventoryClicks() {
        return false;
    }

    /** Called for clicks in the player's own inventory (already cancelled unless allowed). */
    protected void onPlayerInventoryClick(InventoryClickEvent event) {
    }

    /**
     * Called before button dispatch for clicks in the GUI. Return true to consume the click
     * (e.g. Trophies placing the trophy held on the cursor).
     */
    protected boolean onTopClick(InventoryClickEvent event) {
        return false;
    }

    /** Called when the GUI closes for any reason (player, navigation, plugin disable). */
    protected void onClose(InventoryCloseEvent event) {
    }

    // ------------------------------------------------------------------ dispatch (called by GuiListener)

    final void dispatchTopClick(InventoryClickEvent event) {
        if (onTopClick(event)) return;
        GuiButton button = buttons.get(event.getRawSlot());
        if (button != null) button.handleClick(event);
    }

    final void dispatchBottomClick(InventoryClickEvent event) {
        onPlayerInventoryClick(event);
    }

    final boolean playerInventoryClicksAllowed() {
        return allowPlayerInventoryClicks();
    }

    final void fireClose(InventoryCloseEvent event) {
        onClose(event);
    }

    // ------------------------------------------------------------------ accessors

    @Override
    public Inventory getInventory() {
        return inventory;
    }

    public Player getViewer() {
        return viewer;
    }

    public P getPlugin() {
        return plugin;
    }
}
