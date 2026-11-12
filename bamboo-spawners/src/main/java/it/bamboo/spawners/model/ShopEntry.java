package it.bamboo.spawners.model;

import it.bamboo.core.gui.ItemTemplate;
import org.bukkit.entity.EntityType;

/**
 * A spawner sold in the shop. The rule decides availability and price; the price is per spawner
 * (multiplied by the quantity bought).
 *
 * @param icon optional custom icon; null = the mob's spawn egg
 * @param slot slot inside the category page, or -1 for "next free slot"
 */
public record ShopEntry(String id, String category, EntityType type, int level, AccessRule rule, ItemTemplate icon, int slot) {

    public ShopEntry withRule(AccessRule r) {
        return new ShopEntry(id, category, type, level, r, icon, slot);
    }

    public ShopEntry withLevel(int l) {
        return new ShopEntry(id, category, type, Math.max(1, l), rule, icon, slot);
    }
}
