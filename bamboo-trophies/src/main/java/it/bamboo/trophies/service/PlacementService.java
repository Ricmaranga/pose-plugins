package it.bamboo.trophies.service;

import it.bamboo.trophies.BambooTrophies;
import it.bamboo.trophies.model.PlayerTrophyData;
import it.bamboo.trophies.model.Trophy;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

/**
 * Placing a trophy in a player's own showcase, the same way from every entry point (cursor drop, shift-click,
 * clicking the item in the inventory, clicking an available slot). Callers remove the item only after success.
 */
public final class PlacementService {

    public static final String BYPASS_PERMISSION = "bbtrophies.bypass-unlock";

    private final BambooTrophies plugin;

    public PlacementService(BambooTrophies plugin) {
        this.plugin = plugin;
    }

    /** Checks, places, saves, messages and plays the effect. @return true if the trophy was placed. */
    public boolean place(Player player, String trophyId) {
        Trophy trophy = plugin.trophies().get(trophyId);
        if (trophy == null) {
            plugin.messages().send(player, "trophy.gone");
            return false;
        }
        PlayerTrophyData data = plugin.players().get(player.getUniqueId());
        if (data.isPlaced(trophy.id())) {
            plugin.messages().send(player, "trophy.already-placed");
            return false;
        }
        if (trophy.placementMode() == Trophy.PlacementMode.UNLOCK_REQUIRED && !data.isUnlocked(trophy.id())
                && !player.hasPermission(BYPASS_PERMISSION)) {
            plugin.messages().send(player, "trophy.locked");
            return false;
        }
        data.place(trophy.id());
        if (trophy.placementMode() == Trophy.PlacementMode.ALWAYS_PLACEABLE) data.unlock(trophy.id());
        plugin.players().save(player.getUniqueId());
        plugin.messages().send(player, "trophy.placed", "name", trophy.name());
        plugin.particles().placementEffect(player, trophy.particleColor());
        return true;
    }

    /** Places a trophy the player carries in their inventory, consuming one item. */
    public boolean placeFromInventory(Player player, String trophyId) {
        PlayerInventory inv = player.getInventory();
        Trophy trophy = plugin.trophies().get(trophyId);
        String wanted = trophy == null ? trophyId : trophy.id();
        int slot = -1;
        ItemStack[] contents = inv.getContents();
        for (int i = 0; i < contents.length; i++) {
            if (wanted.equalsIgnoreCase(String.valueOf(plugin.items().trophyId(contents[i])))) {
                slot = i;
                break;
            }
        }
        if (slot < 0) {
            plugin.messages().send(player, "trophy.need-item");
            return false;
        }
        if (!place(player, wanted)) return false;
        inv.setItem(slot, minusOne(contents[slot]));
        return true;
    }

    /** One fewer of this stack, or null when it was the last one. */
    public static ItemStack minusOne(ItemStack stack) {
        if (stack == null || stack.getAmount() <= 1) return null;
        ItemStack copy = stack.clone();
        copy.setAmount(stack.getAmount() - 1);
        return copy;
    }
}
