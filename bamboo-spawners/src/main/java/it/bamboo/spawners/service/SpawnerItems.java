package it.bamboo.spawners.service;

import it.bamboo.core.text.Text;
import it.bamboo.spawners.BambooSpawners;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.BlockState;
import org.bukkit.block.CreatureSpawner;
import org.bukkit.entity.EntityType;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BlockStateMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.Locale;

/**
 * Creates and reads spawner items.
 * <p>
 * Type and level live in the item's PDC (tamper-checked on placement). The vanilla spawner block-state is set
 * too, so the item still places a correct spawner if BambooSpawners is ever removed, and other plugins see the mob.
 * Identical type + level produce identical items, so they stack in inventories.
 */
public final class SpawnerItems {

    /** What a spawner item represents. {@code custom} is false for vanilla spawner items (no PDC). */
    public record Info(EntityType type, int level, boolean custom) {
    }

    private final BambooSpawners plugin;
    private final NamespacedKey typeKey;
    private final NamespacedKey levelKey;

    public SpawnerItems(BambooSpawners plugin) {
        this.plugin = plugin;
        this.typeKey = new NamespacedKey(plugin, "spawner_type");
        this.levelKey = new NamespacedKey(plugin, "spawner_level");
    }

    public ItemStack create(EntityType type, int level, int amount) {
        ItemStack item = new ItemStack(Material.SPAWNER, Math.max(1, Math.min(64, amount)));
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return item;
        int max = plugin.upgrades().track(type).maxLevel();
        int lvl = Math.max(1, Math.min(max, level));
        if (meta instanceof BlockStateMeta bsm) {
            BlockState state = bsm.getBlockState();
            if (state instanceof CreatureSpawner cs) {
                cs.setSpawnedType(type);
                bsm.setBlockState(cs);
            }
        }
        String typeName = plugin.names().entity(type);
        meta.setDisplayName(Text.color(Text.apply(plugin.settings().itemName, "type", typeName, "level", lvl, "max_level", max)));
        meta.setLore(Text.color(Text.applyLines(plugin.settings().itemLore, "type", typeName, "level", lvl, "max_level", max)));
        meta.addItemFlags(ItemFlag.HIDE_ADDITIONAL_TOOLTIP, ItemFlag.HIDE_ATTRIBUTES);
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.set(typeKey, PersistentDataType.STRING, type.name());
        pdc.set(levelKey, PersistentDataType.INTEGER, lvl);
        item.setItemMeta(meta);
        return item;
    }

    /** @return item info, or null if the item is not a spawner or has no mob type. */
    public Info read(ItemStack item) {
        if (item == null || item.getType() != Material.SPAWNER) return null;
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return null;
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        String typeName = pdc.get(typeKey, PersistentDataType.STRING);
        if (typeName != null) {
            try {
                EntityType type = EntityType.valueOf(typeName.toUpperCase(Locale.ROOT));
                Integer level = pdc.get(levelKey, PersistentDataType.INTEGER);
                return new Info(type, level == null ? 1 : Math.max(1, level), true);
            } catch (IllegalArgumentException e) {
                return null; // tampered or from a removed mob type
            }
        }
        if (meta instanceof BlockStateMeta bsm && bsm.hasBlockState() && bsm.getBlockState() instanceof CreatureSpawner cs) {
            EntityType type = cs.getSpawnedType();
            if (type != null) return new Info(type, 1, false);
        }
        return null;
    }

    public boolean isSpawnerItem(ItemStack item) {
        return read(item) != null;
    }
}
