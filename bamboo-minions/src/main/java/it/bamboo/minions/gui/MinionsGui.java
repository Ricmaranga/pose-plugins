package it.bamboo.minions.gui;

import it.bamboo.core.gui.BambooGui;
import it.bamboo.core.item.ItemBuilder;
import it.bamboo.core.item.Skulls;
import it.bamboo.minions.BambooMinions;
import it.bamboo.minions.model.Minion;
import it.bamboo.minions.model.MinionType;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;

/** Base of the bbMinions menus. */
public abstract class MinionsGui extends BambooGui<BambooMinions> {

    protected MinionsGui(BambooMinions plugin, Player viewer, String title, int rows) {
        super(plugin, viewer, title, rows);
    }

    /** Called when a minion changed (null = any): menus showing it redraw. */
    public void onChanged(Minion minion) {
        refresh();
    }

    protected void put(int slot, ItemStack item) {
        if (slot < 0 || slot >= inventory.getSize()) return;
        buttons.remove(slot);
        inventory.setItem(slot, item);
    }

    protected boolean admin() {
        return viewer.hasPermission(BambooMinions.ADMIN);
    }

    protected static ItemStack item(ItemStack base, String name, List<String> lore, boolean glow) {
        ItemBuilder b = ItemBuilder.of(base).name(name).hideExtras().glow(glow);
        if (lore != null && !lore.isEmpty()) b.lore(lore);
        return b.build();
    }

    protected static ItemStack item(Material m, String name, List<String> lore, boolean glow) {
        return item(new ItemStack(m), name, lore, glow);
    }

    /** The minion's face: its type's head, else its owner's skin. */
    protected static ItemStack head(Minion m, MinionType type) {
        String h = type == null ? "owner" : type.head();
        if (h.length() > 40) return Skulls.fromBase64(h);
        return ItemBuilder.of(Material.PLAYER_HEAD).skullOwner(Bukkit.getOfflinePlayer(m.owner())).build();
    }
}
