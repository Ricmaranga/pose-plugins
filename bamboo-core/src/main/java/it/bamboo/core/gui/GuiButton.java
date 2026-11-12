package it.bamboo.core.gui;

import it.bamboo.core.item.ItemBuilder;
import it.bamboo.core.item.Skulls;
import it.bamboo.core.text.Text;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;

/**
 * An item in a GUI slot plus what happens when it is clicked.
 * <p>
 * Same builder API as Trophies' {@code GuiButton}, extended with per-click-type handlers
 * ({@link Builder#onLeft}, {@link Builder#onRight}, {@link Builder#onShiftLeft}, ...).
 * Double-clicks are ignored: a double-click also fires a normal click first, so handling both
 * would trigger actions (and purchases) twice.
 */
public final class GuiButton {

    private final ItemStack itemStack;
    private final int slot;
    private final Consumer<InventoryClickEvent> any;
    private final Consumer<InventoryClickEvent> left;
    private final Consumer<InventoryClickEvent> right;
    private final Consumer<InventoryClickEvent> shiftLeft;
    private final Consumer<InventoryClickEvent> shiftRight;
    private final Consumer<InventoryClickEvent> middle;
    private final Consumer<InventoryClickEvent> drop;

    private GuiButton(Builder b, ItemStack item) {
        this.itemStack = item;
        this.slot = b.slot;
        this.any = b.clickAction;
        this.left = b.left;
        this.right = b.right;
        this.shiftLeft = b.shiftLeft;
        this.shiftRight = b.shiftRight;
        this.middle = b.middle;
        this.drop = b.drop;
    }

    public ItemStack getItemStack() {
        return itemStack;
    }

    public int getSlot() {
        return slot;
    }

    /** Copy placed in another slot (handy for templates). */
    public GuiButton atSlot(int newSlot) {
        Builder b = builder().customItem(itemStack).slot(newSlot);
        b.clickAction = any;
        b.left = left;
        b.right = right;
        b.shiftLeft = shiftLeft;
        b.shiftRight = shiftRight;
        b.middle = middle;
        b.drop = drop;
        return new GuiButton(b, itemStack);
    }

    public boolean hasAction() {
        return any != null || left != null || right != null || shiftLeft != null || shiftRight != null || middle != null || drop != null;
    }

    public void handleClick(InventoryClickEvent event) {
        ClickType type = event.getClick();
        if (type == ClickType.DOUBLE_CLICK) return;
        Consumer<InventoryClickEvent> handler = switch (type) {
            case SHIFT_LEFT -> first(shiftLeft, left, any);
            case SHIFT_RIGHT -> first(shiftRight, right, any);
            case LEFT -> first(left, any);
            case RIGHT -> first(right, any);
            case MIDDLE -> first(middle, any);
            case DROP, CONTROL_DROP -> first(drop, any);
            default -> any;
        };
        if (handler != null) handler.accept(event);
    }

    @SafeVarargs
    private static Consumer<InventoryClickEvent> first(Consumer<InventoryClickEvent>... options) {
        for (Consumer<InventoryClickEvent> c : options) if (c != null) return c;
        return null;
    }

    // ----------------------------------------------------------------- static helpers (Trophies-compatible)

    public static Builder builder() {
        return new Builder();
    }

    /** Kept for compatibility with existing code; same as {@link Text#color(String)}. */
    public static String colorize(String text) {
        return Text.color(text);
    }

    /** Kept for compatibility with existing code; same as {@link Skulls#fromBase64(String)}. */
    public static ItemStack createCustomSkull(String base64Texture) {
        return Skulls.fromBase64(base64Texture);
    }

    public static GuiButton backButton(int slot, Consumer<InventoryClickEvent> action) {
        return builder().material(Material.ARROW).name("&c← Back").lore("&7Return to the previous menu").slot(slot).onClick(action).build();
    }

    public static GuiButton closeButton(int slot) {
        return builder().material(Material.BARRIER).name("&c✖ Close").lore("&7Close this menu").slot(slot)
                .onClick(e -> {
                    if (e.getInventory().getHolder() instanceof BambooGui<?> gui) gui.close();
                    else e.getWhoClicked().closeInventory();
                }).build();
    }

    public static GuiButton filler(int slot, Material material) {
        return builder().material(material).name(" ").slot(slot).build();
    }

    public static GuiButton toggle(int slot, String label, boolean currentState, Consumer<InventoryClickEvent> action) {
        String stateText = currentState ? "&aEnabled" : "&cDisabled";
        Material mat = currentState ? Material.LIME_DYE : Material.GRAY_DYE;
        return builder().material(mat).name(label).lore("&7Current: " + stateText, "&7Click to toggle").slot(slot).onClick(action).build();
    }

    public static GuiButton pageButton(int slot, boolean isNext, Consumer<InventoryClickEvent> action) {
        return builder()
                .material(isNext ? Material.SPECTRAL_ARROW : Material.ARROW)
                .name(isNext ? "&a→ Next Page" : "&a← Previous Page")
                .slot(slot)
                .onClick(action)
                .build();
    }

    // ----------------------------------------------------------------- builder

    public static final class Builder {
        private Material material = Material.STONE;
        private ItemStack customItem;
        private String name = "";
        private List<String> lore = new ArrayList<>();
        private int slot;
        private int amount = 1;
        private boolean enchanted;
        private String skullTexture;
        private OfflinePlayer skullOwner;
        private Integer customModelData;
        private boolean hideExtras = true;
        private Consumer<InventoryClickEvent> clickAction;
        private Consumer<InventoryClickEvent> left;
        private Consumer<InventoryClickEvent> right;
        private Consumer<InventoryClickEvent> shiftLeft;
        private Consumer<InventoryClickEvent> shiftRight;
        private Consumer<InventoryClickEvent> middle;
        private Consumer<InventoryClickEvent> drop;

        public Builder material(Material material) {
            if (material != null && material.isItem()) this.material = material;
            return this;
        }

        /** Uses a copy of this item as the base (its name/lore are replaced only if set here). */
        public Builder customItem(ItemStack item) {
            this.customItem = item == null ? null : item.clone();
            return this;
        }

        public Builder name(String name) {
            this.name = name == null ? "" : name;
            return this;
        }

        public Builder lore(String... lines) {
            this.lore = new ArrayList<>(Arrays.asList(lines));
            return this;
        }

        public Builder lore(List<String> lines) {
            this.lore = lines == null ? new ArrayList<>() : new ArrayList<>(lines);
            return this;
        }

        public Builder addLore(String line) {
            this.lore.add(line);
            return this;
        }

        public Builder addLore(List<String> lines) {
            if (lines != null) this.lore.addAll(lines);
            return this;
        }

        public Builder slot(int slot) {
            this.slot = slot;
            return this;
        }

        public Builder amount(int amount) {
            this.amount = Math.max(1, Math.min(99, amount));
            return this;
        }

        /** Enchantment glint (no fake enchantment is added). */
        public Builder enchanted(boolean enchanted) {
            this.enchanted = enchanted;
            return this;
        }

        /** Alias of {@link #enchanted(boolean)}. */
        public Builder glow(boolean glow) {
            return enchanted(glow);
        }

        public Builder skullTexture(String base64) {
            this.skullTexture = base64;
            return this;
        }

        public Builder skullOwner(OfflinePlayer player) {
            this.skullOwner = player;
            return this;
        }

        public Builder customModelData(Integer data) {
            this.customModelData = data;
            return this;
        }

        /** By default attributes and extra tooltips are hidden on icons; pass false to show them. */
        public Builder hideExtras(boolean hide) {
            this.hideExtras = hide;
            return this;
        }

        /** Fallback handler for every click type that has no specific handler. */
        public Builder onClick(Consumer<InventoryClickEvent> action) {
            this.clickAction = action;
            return this;
        }

        public Builder onLeft(Consumer<InventoryClickEvent> action) {
            this.left = action;
            return this;
        }

        public Builder onRight(Consumer<InventoryClickEvent> action) {
            this.right = action;
            return this;
        }

        public Builder onShiftLeft(Consumer<InventoryClickEvent> action) {
            this.shiftLeft = action;
            return this;
        }

        public Builder onShiftRight(Consumer<InventoryClickEvent> action) {
            this.shiftRight = action;
            return this;
        }

        public Builder onMiddle(Consumer<InventoryClickEvent> action) {
            this.middle = action;
            return this;
        }

        public Builder onDrop(Consumer<InventoryClickEvent> action) {
            this.drop = action;
            return this;
        }

        public GuiButton build() {
            ItemBuilder ib;
            if (customItem != null) {
                ib = ItemBuilder.of(customItem);
            } else if (skullTexture != null && !skullTexture.isEmpty()) {
                ib = ItemBuilder.head(skullTexture);
            } else {
                ib = ItemBuilder.of(material);
            }
            ib.amount(amount);
            if (!name.isEmpty()) ib.name(name);
            if (!lore.isEmpty()) ib.lore(lore);
            if (enchanted) ib.glow(true);
            if (customModelData != null) ib.customModelData(customModelData);
            if (hideExtras) ib.hideExtras();
            if (skullOwner != null) ib.skullOwner(skullOwner);
            return new GuiButton(this, ib.build());
        }
    }
}
