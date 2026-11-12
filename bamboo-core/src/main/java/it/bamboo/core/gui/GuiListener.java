package it.bamboo.core.gui;

import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

import java.util.logging.Level;

/**
 * The single listener behind every Bamboo GUI on the server.
 * <p>
 * Fixes Trophies 2.0.1's item-loss bug: clicks in the player's inventory are now cancelled too, so a shift-click
 * can no longer move an item into a GUI (where it was deleted on the next page change).
 * <p>
 * Two handlers: {@code NORMAL} cancels and dispatches; {@code HIGHEST} re-applies the cancellation in case
 * another plugin un-cancelled the event in between.
 */
public final class GuiListener implements Listener {

    private final GuiManager manager;

    public GuiListener(GuiManager manager) {
        this.manager = manager;
    }

    private BambooGui<?> guiOf(HumanEntity who, Inventory top) {
        if (!(who instanceof Player p)) return null;
        BambooGui<?> tracked = manager.get(p);
        if (tracked != null && tracked.getInventory() == top) return tracked;
        // Fallback for GUIs opened without BambooGui.open(). Only custom inventories (no location) are checked,
        // so we never trigger the expensive block-state snapshot of a real chest.
        if (top.getLocation() == null) {
            InventoryHolder holder = top.getHolder();
            if (holder instanceof BambooGui<?> gui) return gui;
        }
        return null;
    }

    private static boolean isAllowedBottomClick(BambooGui<?> gui, InventoryClickEvent e, boolean inTop) {
        if (inTop || !gui.playerInventoryClicksAllowed()) return false;
        InventoryAction a = e.getAction();
        // These actions can move items INTO the GUI or pull GUI items out, even when clicking the bottom.
        return a != InventoryAction.MOVE_TO_OTHER_INVENTORY
                && a != InventoryAction.COLLECT_TO_CURSOR
                && a != InventoryAction.UNKNOWN
                && e.getClick() != ClickType.DOUBLE_CLICK;
    }

    @EventHandler(priority = EventPriority.NORMAL)
    public void onClick(InventoryClickEvent e) {
        Inventory top = e.getView().getTopInventory();
        BambooGui<?> gui = guiOf(e.getWhoClicked(), top);
        if (gui == null) return;

        boolean vetoedEarlier = e.isCancelled();
        int raw = e.getRawSlot();
        boolean inTop = raw >= 0 && raw < top.getSize();
        if (!isAllowedBottomClick(gui, e, inTop)) e.setCancelled(true);

        // A lower-priority listener already handled and cancelled it (e.g. Trophies' placement listener).
        if (vetoedEarlier) return;
        if (inTop && manager.isSpam(e.getWhoClicked().getUniqueId())) return;

        GuiManager.enterDispatch();
        try {
            if (inTop) gui.dispatchTopClick(e);
            else gui.dispatchBottomClick(e);
        } catch (RuntimeException ex) {
            gui.getPlugin().getLogger().log(Level.SEVERE, "Error in GUI click handler of " + gui.getClass().getSimpleName(), ex);
        } finally {
            GuiManager.exitDispatch();
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void enforce(InventoryClickEvent e) {
        Inventory top = e.getView().getTopInventory();
        BambooGui<?> gui = guiOf(e.getWhoClicked(), top);
        if (gui == null) return;
        int raw = e.getRawSlot();
        boolean inTop = raw >= 0 && raw < top.getSize();
        if (!isAllowedBottomClick(gui, e, inTop)) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.NORMAL)
    public void onDrag(InventoryDragEvent e) {
        Inventory top = e.getView().getTopInventory();
        BambooGui<?> gui = guiOf(e.getWhoClicked(), top);
        if (gui == null) return;
        boolean touchesTop = false;
        for (int raw : e.getRawSlots()) {
            if (raw < top.getSize()) {
                touchesTop = true;
                break;
            }
        }
        if (touchesTop || !gui.playerInventoryClicksAllowed()) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onClose(InventoryCloseEvent e) {
        if (!(e.getPlayer() instanceof Player p)) return;
        BambooGui<?> gui = manager.get(p);
        if (gui == null || gui.getInventory() != e.getInventory()) return;
        manager.untrack(p.getUniqueId(), gui);
        try {
            gui.fireClose(e);
        } catch (RuntimeException ex) {
            gui.getPlugin().getLogger().log(Level.SEVERE, "Error in GUI close handler of " + gui.getClass().getSimpleName(), ex);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        manager.forget(e.getPlayer().getUniqueId());
    }

    /** Closes a plugin's GUIs before it is gone; otherwise a GUI open during /reload would lose its protection. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onPluginDisable(PluginDisableEvent e) {
        manager.closeAll(e.getPlugin());
    }
}
