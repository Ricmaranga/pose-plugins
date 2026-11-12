package it.bamboo.spawners.gui.admin;

import it.bamboo.core.gui.GuiButton;
import it.bamboo.core.gui.PaginatedGui;
import it.bamboo.spawners.BambooSpawners;
import it.bamboo.spawners.model.AccessRule;
import it.bamboo.spawners.model.ShopCategory;
import it.bamboo.spawners.model.ShopEntry;
import it.bamboo.spawners.service.Names;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

/**
 * Entries of one shop category, including disabled ones. New entries start DISABLED and FREE, so a spawner
 * can never be given away by accident before the admin sets its price.
 */
public final class ShopEntryListMenu extends PaginatedGui<BambooSpawners, ShopEntry> {

    private final String categoryId;

    public ShopEntryListMenu(BambooSpawners plugin, Player viewer, String categoryId, int page) {
        super(plugin, viewer, "&8Shop: " + categoryId, 6, page);
        this.categoryId = categoryId;
    }

    @Override
    protected List<ShopEntry> entries() {
        ShopCategory c = plugin.shop().category(categoryId);
        if (c == null) {
            abort(plugin.messages().get("shop.category-missing"));
            return List.of();
        }
        return new ArrayList<>(c.entries());
    }

    @Override
    protected GuiButton entryButton(ShopEntry e, int slot) {
        List<String> lore = new ArrayList<>();
        lore.add("&7Id: &f" + e.id());
        lore.add("&7Level: &f" + e.level());
        lore.add("&7Enabled: " + (e.rule().enabled() ? "&ayes" : "&cno"));
        lore.add("&7Availability: &f" + e.rule().availability());
        lore.add("&7Price:");
        lore.addAll(List.of(plugin.feedback().costLines(e.rule().price()).split("\n")));
        lore.add("");
        lore.add("&eClick to edit");
        return GuiButton.builder().material(e.rule().enabled() ? Names.eggOf(e.type()) : Material.GRAY_DYE)
                .name("&e" + plugin.names().entity(e.type()) + " spawner").lore(lore).slot(slot)
                .onLeft(ev -> navigate(() -> new ShopEntryEditMenu(plugin, viewer, e.id())))
                .build();
    }

    @Override
    protected void decorate() {
        int size = inventory.getSize();
        setButton(GuiButton.backButton(size - 9, e -> navigate(() -> new ShopAdminMenu(plugin, viewer, 0))));
        setButton(GuiButton.builder().material(Material.EMERALD).name("&aAdd a spawner")
                .lore("&7Created disabled and free:", "&7set its price, then enable it.", "", "&eClick to pick a mob")
                .slot(size - 1)
                .onLeft(e -> navigate(() -> new EntityPickerMenu(plugin, viewer, type -> {
                    ShopCategory c = plugin.shop().category(categoryId);
                    if (c == null) return;
                    String id = plugin.shop().freeEntryId(type);
                    c.entries().add(new ShopEntry(id, categoryId, type, 1, AccessRule.OPEN.withEnabled(false), null, -1, null));
                    plugin.scheduleShopSave();
                    new ShopEntryEditMenu(plugin, viewer, id).open();
                }, () -> new ShopEntryListMenu(plugin, viewer, categoryId, page).open()))).build());
    }
}
