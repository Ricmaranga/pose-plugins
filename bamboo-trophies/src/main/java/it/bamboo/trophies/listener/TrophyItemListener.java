package it.bamboo.trophies.listener;

import it.bamboo.core.gui.BambooGui;
import it.bamboo.trophies.BambooTrophies;
import it.bamboo.trophies.service.PlacementService;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

/**
 * Trophy items outside the showcase:
 * <ul>
 *     <li>Clicking one in your own inventory screen places it in your showcase.</li>
 *     <li>They can't be put in containers (click, shift-click, number key, off-hand key or drag).</li>
 * </ul>
 * bbCore menus are left alone: the showcase handles its own trophy clicks, every other menu blocks items anyway.
 */
public final class TrophyItemListener implements Listener {

    private final BambooTrophies plugin;

    public TrophyItemListener(BambooTrophies plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        Inventory top = event.getView().getTopInventory();
        if (top.getHolder() instanceof BambooGui<?>) return;
        if (top.getType() == InventoryType.CRAFTING) placeFromOwnInventory(event, player);
        else blockContainerStorage(event, player, top);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onDrag(InventoryDragEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        Inventory top = event.getView().getTopInventory();
        if (top.getHolder() instanceof BambooGui<?> || top.getType() == InventoryType.CRAFTING) return;
        if (!plugin.items().isTrophy(event.getOldCursor())) return;
        for (int raw : event.getRawSlots()) {
            if (raw < top.getSize()) {
                event.setCancelled(true);
                plugin.messages().send(player, "trophy.no-storage");
                return;
            }
        }
    }

    private void placeFromOwnInventory(InventoryClickEvent event, Player player) {
        if (!(event.getClickedInventory() instanceof PlayerInventory inv)) return;
        ItemStack clicked = event.getCurrentItem();
        String trophyId = plugin.items().trophyId(clicked);
        if (trophyId == null || !isPlacementClick(event.getClick())) return;
        event.setCancelled(true);
        if (plugin.placement().place(player, trophyId)) inv.setItem(event.getSlot(), PlacementService.minusOne(clicked));
    }

    private static boolean isPlacementClick(ClickType click) {
        return click == ClickType.LEFT || click == ClickType.RIGHT || click == ClickType.SHIFT_LEFT || click == ClickType.SHIFT_RIGHT;
    }

    /** Only moves INTO the container are blocked: a trophy that is already inside can still be taken out. */
    private void blockContainerStorage(InventoryClickEvent event, Player player, Inventory top) {
        boolean blocked;
        if (event.getClickedInventory() == top) {
            blocked = plugin.items().isTrophy(event.getCursor())
                    || (event.getClick() == ClickType.NUMBER_KEY && plugin.items().isTrophy(player.getInventory().getItem(event.getHotbarButton())))
                    || (event.getClick() == ClickType.SWAP_OFFHAND && plugin.items().isTrophy(player.getInventory().getItemInOffHand()));
        } else {
            blocked = event.getAction() == InventoryAction.MOVE_TO_OTHER_INVENTORY && plugin.items().isTrophy(event.getCurrentItem());
        }
        if (blocked) {
            event.setCancelled(true);
            plugin.messages().send(player, "trophy.no-storage");
        }
    }
}
