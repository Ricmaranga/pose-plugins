package it.bamboo.spawners.gui.admin;

import it.bamboo.core.BambooCore;
import it.bamboo.core.gui.BambooGui;
import it.bamboo.core.gui.GuiButton;
import it.bamboo.core.util.Numbers;
import it.bamboo.spawners.BambooSpawners;
import it.bamboo.spawners.model.BulkDiscounts;
import it.bamboo.spawners.model.ShopCategory;
import it.bamboo.spawners.model.ShopEntry;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Edits bulk discounts: the shop-wide list ({@code entryId == null}) or one entry's own list.
 * An entry without its own list uses the shop's; it can copy the shop's list to start its own, or go back.
 */
public final class BulkDiscountMenu extends BambooGui<BambooSpawners> {

    private static final int[] TIER_SLOTS = {10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25};
    private final String entryId; // null = shop-wide

    public BulkDiscountMenu(BambooSpawners plugin, Player viewer, String entryId) {
        super(plugin, viewer, entryId == null ? "&8Bulk discounts: whole shop" : "&8Bulk discounts: " + entryId, 4);
        this.entryId = entryId;
    }

    private ShopEntry entry() {
        return entryId == null ? null : plugin.shop().entry(entryId);
    }

    /** The list being edited, or null while the entry uses the shop's list. */
    private BulkDiscounts editing() {
        if (entryId == null) return plugin.shop().discounts();
        ShopEntry e = entry();
        return e == null ? null : e.discounts();
    }

    private void store(BulkDiscounts d) {
        if (entryId == null) {
            plugin.shop().setDiscounts(d);
        } else {
            ShopEntry e = entry();
            if (e == null) return;
            ShopCategory c = plugin.shop().category(e.category());
            if (c == null) return;
            c.replace(e.withDiscounts(d));
        }
        plugin.scheduleShopSave();
    }

    @Override
    protected void build() {
        if (entryId != null && entry() == null) {
            abort(plugin.messages().get("shop.entry-unavailable"));
            return;
        }
        BulkDiscounts list = editing();
        BulkDiscounts shown = list != null ? list : plugin.shop().discounts();
        boolean inherited = list == null;

        List<String> info = new ArrayList<>(List.of(
                "&7Buying several spawners at once costs less.",
                "&7The best tier reached applies to the",
                "&7whole purchase: with &f5+ -5%&7 and &f16+ -10%&7,",
                "&7buying 20 gives 10% off all 20."));
        if (entryId != null) {
            info.add("");
            info.add(inherited ? "&eThis entry uses the shop's discounts." : "&eThis entry has its own discounts.");
        }
        setButton(GuiButton.builder().material(Material.BOOK).name("&eBulk discounts").lore(info).slot(4).build());

        List<BulkDiscounts.Tier> tiers = shown.tiers();
        for (int i = 0; i < tiers.size() && i < TIER_SLOTS.length; i++) {
            BulkDiscounts.Tier t = tiers.get(i);
            GuiButton.Builder b = GuiButton.builder().material(Material.GOLD_NUGGET).amount(Math.min(64, t.min()))
                    .name("&e" + t.min() + "+ spawners: &a-" + BulkDiscounts.percentText(t.percent()) + "%")
                    .slot(TIER_SLOTS[i]);
            if (inherited) {
                b.lore("&8From the shop's list.");
            } else {
                int min = t.min();
                b.lore("&aLeft-click &7change the percent", "&eRight-click &7change the quantity", "&cShift-right-click &7remove")
                        .onLeft(e -> askPercent(min))
                        .onRight(e -> askQuantity(min, newMin -> {
                            BulkDiscounts cur = editing();
                            if (cur != null) store(cur.moved(min, newMin));
                            open();
                        }))
                        .onShiftRight(e -> {
                            BulkDiscounts cur = editing();
                            if (cur != null) store(cur.without(min));
                            refresh();
                        });
            }
            setButton(b.build());
        }
        if (tiers.isEmpty()) {
            setButton(GuiButton.builder().material(Material.BARRIER).name("&7No discounts")
                    .lore(inherited ? "&7The shop has none either." : "&7Players pay the full price for any quantity.")
                    .slot(13).build());
        }

        if (inherited) {
            setButton(GuiButton.builder().material(Material.WRITABLE_BOOK).name("&aGive this entry its own discounts")
                    .lore("&7Starts from a copy of the shop's list.", "&7An empty list means no discount", "&7for this entry.", "", "&eClick")
                    .slot(31)
                    .onLeft(e -> {
                        store(plugin.shop().discounts());
                        refresh();
                    }).build());
        } else {
            setButton(GuiButton.builder().material(Material.LIME_DYE).name("&aAdd a discount")
                    .lore("&7Type the quantity, then the percent.", "", "&eClick")
                    .slot(31)
                    .onLeft(e -> askQuantity(-1, this::askPercent))
                    .build());
            if (entryId != null) {
                setButton(GuiButton.builder().material(Material.STRUCTURE_VOID).name("&eUse the shop's discounts again")
                        .lore("&7Deletes this entry's own list.", "", "&cShift-right-click")
                        .slot(35)
                        .onShiftRight(e -> {
                            store(null);
                            refresh();
                        }).build());
            }
        }

        setButton(GuiButton.backButton(27, e -> navigate(() -> entryId == null
                ? new ShopAdminMenu(plugin, viewer, 0)
                : new ShopEntryEditMenu(plugin, viewer, entryId))));
        fillEmpty(GuiButton.filler(0, Material.GRAY_STAINED_GLASS_PANE));
    }

    /**
     * Asks for a quantity ({@code current} = the tier being moved, -1 for a new one) and hands a valid one to
     * {@code then}, which must reopen the menu. Invalid input or cancel reopens it here.
     */
    private void askQuantity(int current, Consumer<Integer> then) {
        int max = plugin.settings().maxPurchase;
        close();
        BambooCore.get().chatInput().prompt(plugin, viewer,
                plugin.messages().get("admin.enter-discount-min", "min", BulkDiscounts.MIN_QUANTITY, "max", max),
                text -> {
                    Integer v = Numbers.parseInt(text);
                    if (v == null || v < BulkDiscounts.MIN_QUANTITY || v > max) {
                        plugin.messages().send(viewer, "admin.invalid-discount", "input", text, "min", BulkDiscounts.MIN_QUANTITY, "max", max);
                        open();
                        return;
                    }
                    if (v == current) {
                        open();
                        return;
                    }
                    then.accept(v);
                }, this::open);
    }

    /** Asks for the percent of the tier for {@code min} (creating it if needed), then reopens the menu. */
    private void askPercent(int min) {
        close();
        BambooCore.get().chatInput().prompt(plugin, viewer,
                plugin.messages().get("admin.enter-discount-percent", "min", min),
                text -> {
                    Double v = Numbers.parseDouble(text.replace("%", ""));
                    if (v == null || v < 0 || v > 100) {
                        plugin.messages().send(viewer, "admin.invalid-discount", "input", text, "min", 0, "max", 100);
                    } else {
                        BulkDiscounts cur = editing();
                        if (cur != null) store(cur.with(new BulkDiscounts.Tier(min, v)));
                    }
                    open();
                }, this::open);
    }
}
