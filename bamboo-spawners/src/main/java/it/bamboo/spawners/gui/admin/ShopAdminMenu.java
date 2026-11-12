package it.bamboo.spawners.gui.admin;

import it.bamboo.core.gui.GuiButton;
import it.bamboo.core.gui.PaginatedGui;
import it.bamboo.spawners.BambooSpawners;
import it.bamboo.spawners.model.BulkDiscounts;
import it.bamboo.spawners.model.ShopCategory;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

/** Shop categories (categories themselves, their icons and titles are edited in shop.yml). */
public final class ShopAdminMenu extends PaginatedGui<BambooSpawners, ShopCategory> {

    public ShopAdminMenu(BambooSpawners plugin, Player viewer, int page) {
        super(plugin, viewer, "&8Shop editor", 4, page);
    }

    @Override
    protected List<ShopCategory> entries() {
        return plugin.shop().categories();
    }

    @Override
    protected GuiButton entryButton(ShopCategory c, int slot) {
        long enabled = c.entries().stream().filter(e -> e.rule().enabled()).count();
        return c.icon().withSlot(slot).toBuilder("count", c.entries().size())
                .lore("&7Id: &f" + c.id(), "&7Entries: &f" + c.entries().size() + " &8(" + enabled + " enabled)", "", "&eClick to edit entries")
                .onLeft(e -> navigate(() -> new ShopEntryListMenu(plugin, viewer, c.id(), 0)))
                .build();
    }

    @Override
    protected void decorate() {
        setButton(GuiButton.backButton(inventory.getSize() - 9, e -> navigate(() -> new AdminMenu(plugin, viewer))));
        setButton(GuiButton.builder().material(Material.GOLD_NUGGET).name("&eBulk discounts")
                .lore(discountLore(plugin.shop().discounts()))
                .slot(inventory.getSize() - 1) // the page counter is in the middle of the bar
                .onLeft(e -> navigate(() -> new BulkDiscountMenu(plugin, viewer, null)))
                .build());
    }

    /** "5+ spawners: -5%" lines, or "none". */
    static List<String> discountLore(BulkDiscounts d) {
        List<String> lore = new ArrayList<>();
        lore.add("&7Cheaper when buying several at once.");
        if (d.isEmpty()) lore.add("&8None");
        for (BulkDiscounts.Tier t : d.tiers()) {
            lore.add("&8 • &f" + t.min() + "+ &7spawners: &a-" + BulkDiscounts.percentText(t.percent()) + "%");
        }
        lore.add("");
        lore.add("&eClick to edit");
        return lore;
    }
}
