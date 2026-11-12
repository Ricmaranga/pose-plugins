package it.bamboo.trophies.gui.admin;

import it.bamboo.core.gui.BambooGui;
import it.bamboo.core.gui.GuiButton;
import it.bamboo.trophies.BambooTrophies;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** {@code /trophies admin}: entry point of the in-game editor. */
public final class AdminMenu extends BambooGui<BambooTrophies> {

    public AdminMenu(BambooTrophies plugin, Player viewer) {
        super(plugin, viewer, "&4&lTrophies Admin", 3);
    }

    @Override
    protected void build() {
        setButton(GuiButton.builder().material(Material.GOLD_BLOCK).name("&6Manage Trophies")
                .lore("&7Create, edit, and delete trophies").slot(11)
                .onClick(e -> navigate(() -> new TrophyListMenu(plugin, viewer, 0))).build());
        setButton(GuiButton.builder().material(Material.CHEST).name("&bShowcase Settings")
                .lore("&7Configure showcase size and", "&7appearance for all players").slot(13)
                .onClick(e -> navigate(() -> new ShowcaseSettingsMenu(plugin, viewer))).build());
        setButton(GuiButton.builder().material(Material.PLAYER_HEAD).name("&aView Player Showcase")
                .lore("&7Browse and inspect a player's", "&7trophy collection").slot(15)
                .onClick(e -> navigate(() -> new PlayerListMenu(plugin, viewer, 0))).build());
        setButton(GuiButton.closeButton(22));
        fillEmpty(GuiButton.filler(0, Material.BLACK_STAINED_GLASS_PANE));
    }
}
