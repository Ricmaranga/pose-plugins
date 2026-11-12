package it.bamboo.core.item;

import it.bamboo.core.text.Text;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.OfflinePlayer;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;

/**
 * Fluent item creation for real items (rewards, tokens, spawner items) and GUI icons.
 * <p>
 * The glow uses {@code setEnchantmentGlintOverride} (1.20.5+), so items no longer carry a hidden fake
 * enchantment (Trophies 2.0.1 used {@code Enchantment.DURABILITY}, which was removed from the API).
 */
public final class ItemBuilder {

    private ItemStack base;
    private String name;
    private List<String> lore;
    private Integer customModelData;
    private boolean glow;
    private final List<ItemFlag> flags = new ArrayList<>();
    private OfflinePlayer skullOwner;
    private final List<Consumer<ItemMeta>> metaEdits = new ArrayList<>();

    private ItemBuilder(ItemStack base) {
        this.base = base;
    }

    public static ItemBuilder of(Material material) {
        return new ItemBuilder(new ItemStack(material == null || !material.isItem() ? Material.STONE : material));
    }

    public static ItemBuilder of(ItemStack item) {
        return new ItemBuilder(item == null ? new ItemStack(Material.STONE) : item.clone());
    }

    public static ItemBuilder head(String base64Texture) {
        return new ItemBuilder(Skulls.fromBase64(base64Texture));
    }

    public ItemBuilder amount(int amount) {
        base.setAmount(Math.max(1, Math.min(base.getMaxStackSize(), amount)));
        return this;
    }

    /** Display name; colour codes are translated. */
    public ItemBuilder name(String name) {
        this.name = name;
        return this;
    }

    public ItemBuilder lore(String... lines) {
        this.lore = new ArrayList<>(Arrays.asList(lines));
        return this;
    }

    public ItemBuilder lore(List<String> lines) {
        this.lore = lines == null ? null : new ArrayList<>(lines);
        return this;
    }

    public ItemBuilder addLore(String... lines) {
        if (this.lore == null) this.lore = new ArrayList<>();
        this.lore.addAll(Arrays.asList(lines));
        return this;
    }

    public ItemBuilder glow(boolean glow) {
        this.glow = glow;
        return this;
    }

    public ItemBuilder customModelData(Integer data) {
        this.customModelData = data == null || data == 0 ? null : data;
        return this;
    }

    public ItemBuilder flags(ItemFlag... flags) {
        this.flags.addAll(Arrays.asList(flags));
        return this;
    }

    /** Hides attributes and the extra tooltip (e.g. "Interact with Spawn Egg" on spawners): typical for icons. */
    public ItemBuilder hideExtras() {
        return flags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ADDITIONAL_TOOLTIP, ItemFlag.HIDE_ENCHANTS);
    }

    public ItemBuilder skullOwner(OfflinePlayer owner) {
        this.skullOwner = owner;
        return this;
    }

    public ItemBuilder pdc(NamespacedKey key, String value) {
        metaEdits.add(m -> m.getPersistentDataContainer().set(key, PersistentDataType.STRING, value));
        return this;
    }

    public ItemBuilder pdc(NamespacedKey key, int value) {
        metaEdits.add(m -> m.getPersistentDataContainer().set(key, PersistentDataType.INTEGER, value));
        return this;
    }

    /** Escape hatch for anything not covered above. */
    public ItemBuilder meta(Consumer<ItemMeta> edit) {
        metaEdits.add(edit);
        return this;
    }

    public ItemStack build() {
        ItemStack item = base.clone();
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return item; // AIR has no meta
        if (name != null) meta.setDisplayName(Text.color(name));
        if (lore != null) meta.setLore(Text.color(lore));
        if (customModelData != null) meta.setCustomModelData(customModelData);
        if (glow) meta.setEnchantmentGlintOverride(true);
        if (!flags.isEmpty()) meta.addItemFlags(flags.toArray(new ItemFlag[0]));
        if (skullOwner != null && meta instanceof SkullMeta skull) skull.setOwningPlayer(skullOwner);
        for (Consumer<ItemMeta> edit : metaEdits) edit.accept(meta);
        item.setItemMeta(meta);
        return item;
    }
}
