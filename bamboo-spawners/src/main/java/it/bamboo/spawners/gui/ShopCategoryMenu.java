package it.bamboo.spawners.gui;

import it.bamboo.core.gui.GuiButton;
import it.bamboo.core.gui.ItemTemplate;
import it.bamboo.core.gui.PaginatedGui;
import it.bamboo.spawners.BambooSpawners;
import it.bamboo.spawners.model.ShopCategory;
import it.bamboo.spawners.model.ShopEntry;
import it.bamboo.spawners.model.UnlockIds;
import it.bamboo.spawners.service.AccessService;
import it.bamboo.spawners.service.Names;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Spawners of one category. Disabled entries are hidden; locked / permission entries are shown with their status,
 * so players can see what exists (and what they could unlock).
 */
public final class ShopCategoryMenu extends PaginatedGui<BambooSpawners, ShopEntry> {

    private static final String MENU = "shop-category";
    private final String categoryId;

    public ShopCategoryMenu(BambooSpawners plugin, Player viewer, String categoryId, int page) {
        super(plugin, viewer, titleOf(plugin, categoryId), plugin.guiConfig().rows(MENU, 6), page);
        this.categoryId = categoryId;
    }

    private static String titleOf(BambooSpawners plugin, String id) {
        ShopCategory c = plugin.shop().category(id);
        return c == null ? "&8Shop" : c.title();
    }

    @Override
    protected List<ShopEntry> entries() {
        ShopCategory c = plugin.shop().category(categoryId);
        if (c == null) {
            abort(plugin.messages().get("shop.category-missing"));
            return List.of();
        }
        List<ShopEntry> list = new ArrayList<>();
        for (ShopEntry e : c.entries()) {
            if (e.rule().enabled() && plugin.settings().isAllowed(e.type())) list.add(e);
        }
        // "slot" in shop.yml is the display order (lower first); -1 keeps file order at the end.
        list.sort(Comparator.comparingInt(e -> e.slot() < 0 ? Integer.MAX_VALUE : e.slot()));
        return list;
    }

    @Override
    protected GuiButton entryButton(ShopEntry entry, int slot) {
        String unlockId = UnlockIds.shop(entry.id());
        AccessService.Denial denial = plugin.access().check(viewer, entry.rule(), unlockId);
        int max = plugin.upgrades().track(entry.type()).maxLevel();
        Ph ph = Ph.of()
                .put("type", plugin.names().entity(entry.type()))
                .put("level", Math.min(entry.level(), max))
                .put("max_level", max)
                .put("costs", plugin.feedback().costLines(entry.rule().price()))
                .put("status", plugin.feedback().status(denial))
                .put("unlock", unlockId)
                .put("credits", plugin.unlocks().get(viewer.getUniqueId(), unlockId).credits());
        ItemTemplate def = ItemTemplate.of(slot, Names.eggOf(entry.type()), "&e{type} Spawner", "&7Price:", "{costs}");
        GuiButton.Builder b;
        if (entry.icon() != null) {
            b = entry.icon().withSlot(slot).toBuilder(ph.array()); // a custom icon in shop.yml wins
        } else {
            // The mob's head (gui.yml mob-heads) or its spawn egg; name and lore from the entry template.
            b = plugin.guiConfig().template(MENU + ".entry", def).withMaterial(Names.eggOf(entry.type())).withSlot(slot)
                    .toBuilder(ph.array()).customItem(plugin.heads().icon(entry.type()));
        }
        if (denial == AccessService.Denial.NONE) {
            b.onLeft(e -> navigate(() -> new ShopPurchaseMenu(plugin, viewer, entry.id(), 1, page)));
        } else {
            b.onLeft(e -> plugin.feedback().denied(viewer, denial, entry.rule(), unlockId));
        }
        return b.build();
    }

    @Override
    protected void decorate() {
        ItemTemplate back = plugin.guiConfig().template(MENU + ".back", ItemTemplate.of(inventory.getSize() - 9, Material.ARROW, "&c← Back"));
        setButton(back.toBuilder().onClick(e -> navigate(() -> new ShopMenu(plugin, viewer))).build());
    }
}
