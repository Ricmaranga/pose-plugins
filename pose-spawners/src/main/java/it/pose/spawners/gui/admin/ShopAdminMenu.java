package it.pose.spawners.gui.admin;

import it.pose.core.gui.GuiButton;
import it.pose.core.gui.PaginatedGui;
import it.pose.spawners.PoseSpawners;
import it.pose.spawners.model.ShopCategory;
import org.bukkit.entity.Player;

import java.util.List;

/** Shop categories (categories themselves, their icons and titles are edited in shop.yml). */
public final class ShopAdminMenu extends PaginatedGui<PoseSpawners, ShopCategory> {

    public ShopAdminMenu(PoseSpawners plugin, Player viewer, int page) {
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
    }
}
