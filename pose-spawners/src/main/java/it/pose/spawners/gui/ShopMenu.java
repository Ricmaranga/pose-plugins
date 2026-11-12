package it.pose.spawners.gui;

import it.pose.core.gui.GuiButton;
import it.pose.core.gui.ItemTemplate;
import it.pose.core.gui.PoseGui;
import it.pose.spawners.PoseSpawners;
import it.pose.spawners.model.ShopCategory;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** Main shop menu: one icon per category (layout and icons from {@code shop.yml}). */
public final class ShopMenu extends PoseGui<PoseSpawners> {

    public ShopMenu(PoseSpawners plugin, Player viewer) {
        super(plugin, viewer, plugin.shop().title(), plugin.shop().rows());
    }

    @Override
    protected void build() {
        for (ShopCategory cat : plugin.shop().categories()) {
            long visible = cat.entries().stream().filter(e -> e.rule().enabled()).count();
            setButton(cat.icon().toBuilder("count", visible)
                    .onClick(e -> navigate(() -> new ShopCategoryMenu(plugin, viewer, cat.id(), 0)))
                    .build());
        }
        ItemTemplate close = plugin.guiConfig().template("shop-menu.close",
                ItemTemplate.of(inventory.getSize() - 5, Material.BARRIER, "&cClose"));
        setButton(close.toBuilder().onClick(e -> close()).build());
        Material filler = plugin.guiConfig().filler("shop-menu", Material.GRAY_STAINED_GLASS_PANE);
        if (!filler.isAir()) fillEmpty(GuiButton.filler(0, filler));
    }
}
