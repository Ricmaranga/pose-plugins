package it.bamboo.spawners.model;

import it.bamboo.core.gui.ItemTemplate;
import org.bukkit.entity.EntityType;

/**
 * A spawner sold in the shop. The rule decides availability and price; the price is per spawner
 * (multiplied by the quantity bought, minus the bulk discount).
 *
 * @param icon      optional custom icon; null = the mob's spawn egg
 * @param slot      slot inside the category page, or -1 for "next free slot"
 * @param discounts this entry's own bulk discounts, or null to use the shop's
 */
public record ShopEntry(String id, String category, EntityType type, int level, AccessRule rule, ItemTemplate icon, int slot,
                        BulkDiscounts discounts) {

    public ShopEntry withRule(AccessRule r) {
        return new ShopEntry(id, category, type, level, r, icon, slot, discounts);
    }

    public ShopEntry withLevel(int l) {
        return new ShopEntry(id, category, type, Math.max(1, l), rule, icon, slot, discounts);
    }

    public ShopEntry withDiscounts(BulkDiscounts d) {
        return new ShopEntry(id, category, type, level, rule, icon, slot, d);
    }
}
