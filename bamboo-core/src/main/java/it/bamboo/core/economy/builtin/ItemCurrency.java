package it.bamboo.core.economy.builtin;

import it.bamboo.core.economy.CurrencyStyle;
import it.bamboo.core.economy.StyledCurrency;
import it.bamboo.core.text.Text;
import it.bamboo.core.util.Players;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;

/**
 * Pay with physical items (e.g. diamonds, or a custom "token" item matched by name / custom model data).
 * Defined in BambooCore's config under {@code currencies.items.<key>}; the id becomes {@code item:<key>}.
 * Only the 36 main inventory slots count, never armour or the off-hand.
 */
public final class ItemCurrency extends StyledCurrency {

    private final Material material;
    private final String requiredName;   // coloured; empty = any name
    private final int customModelData;   // 0 = ignored

    public ItemCurrency(String key, CurrencyStyle style, Material material, String requiredName, int customModelData) {
        super("item:" + key, style);
        this.material = material;
        this.requiredName = requiredName == null || requiredName.isEmpty() ? "" : Text.color(requiredName);
        this.customModelData = customModelData;
    }

    @Override
    public boolean isAvailable() {
        return material != null && material.isItem();
    }

    @Override
    public boolean isWholeNumber() {
        return true;
    }

    public boolean matches(ItemStack item) {
        if (item == null || item.getType() != material) return false;
        if (requiredName.isEmpty() && customModelData == 0) return true;
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return false;
        if (!requiredName.isEmpty() && (!meta.hasDisplayName() || !requiredName.equals(meta.getDisplayName()))) return false;
        return customModelData == 0 || (meta.hasCustomModelData() && meta.getCustomModelData() == customModelData);
    }

    @Override
    public double balance(Player player) {
        long count = 0;
        for (ItemStack s : player.getInventory().getStorageContents()) {
            if (matches(s)) count += s.getAmount();
        }
        return count;
    }

    @Override
    public boolean withdraw(Player player, double amount) {
        int needed = (int) Math.min(Integer.MAX_VALUE, normalize(amount));
        if (needed <= 0) return true;
        if (balance(player) < needed) return false;
        PlayerInventory inv = player.getInventory();
        int size = inv.getStorageContents().length;
        for (int i = 0; i < size && needed > 0; i++) {
            ItemStack s = inv.getItem(i);
            if (!matches(s)) continue;
            int take = Math.min(needed, s.getAmount());
            needed -= take;
            if (take >= s.getAmount()) {
                inv.setItem(i, null);
            } else {
                s.setAmount(s.getAmount() - take);
                inv.setItem(i, s);
            }
        }
        return needed == 0;
    }

    @Override
    public boolean deposit(Player player, double amount) {
        int n = (int) Math.min(Integer.MAX_VALUE, normalize(amount));
        if (n <= 0) return true;
        ItemStack template = new ItemStack(material);
        if (!requiredName.isEmpty() || customModelData != 0) {
            ItemMeta meta = template.getItemMeta();
            if (meta != null) {
                if (!requiredName.isEmpty()) meta.setDisplayName(requiredName);
                if (customModelData != 0) meta.setCustomModelData(customModelData);
                template.setItemMeta(meta);
            }
        }
        Players.giveOrDrop(player, template, n);
        return true;
    }

    @Override
    public Material icon() {
        return material;
    }
}
