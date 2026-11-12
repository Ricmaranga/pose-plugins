package it.bamboo.trophies.service;

import it.bamboo.core.item.ItemBuilder;
import it.bamboo.trophies.BambooTrophies;
import it.bamboo.trophies.model.Trophy;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

/**
 * Physical trophy items. New items carry {@code bbtrophies:trophy_id}; items made by Trophies 2.x carry
 * {@code trophies:trophy_id} and are still recognised, so nothing players hold stops working after the upgrade.
 */
public final class TrophyItems {

    private static final NamespacedKey LEGACY_KEY = NamespacedKey.fromString("trophies:trophy_id");

    private final NamespacedKey key;

    public TrophyItems(BambooTrophies plugin) {
        this.key = new NamespacedKey(plugin, "trophy_id");
    }

    public ItemStack create(Trophy trophy) {
        ItemBuilder b = trophy.hasCustomHead() ? ItemBuilder.head(trophy.customHeadTexture()) : ItemBuilder.of(trophy.material());
        return b.name(trophy.name()).lore(trophy.lore()).glow(true).hideExtras().pdc(key, trophy.id()).build();
    }

    /** @return the trophy id of this item, or null if it is not a trophy. */
    public String trophyId(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return null;
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        String id = pdc.get(key, PersistentDataType.STRING);
        if (id == null && LEGACY_KEY != null) id = pdc.get(LEGACY_KEY, PersistentDataType.STRING);
        return id;
    }

    public boolean isTrophy(ItemStack item) {
        return trophyId(item) != null;
    }
}
