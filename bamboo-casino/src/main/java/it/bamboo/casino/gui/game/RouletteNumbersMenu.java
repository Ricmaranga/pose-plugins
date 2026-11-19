package it.bamboo.casino.gui.game;

import it.bamboo.casino.BambooCasino;
import it.bamboo.casino.config.GuiConfig;
import it.bamboo.casino.engine.roulette.BetBoard.Spot;
import it.bamboo.casino.engine.roulette.Roulette;
import it.bamboo.core.gui.BambooGui;
import it.bamboo.core.gui.GuiButton;
import it.bamboo.core.gui.ItemTemplate;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.Locale;

/**
 * Straight bets (35:1): 0 (and 00) on top, 1-36 below. Works on the roulette table's own board, so the chips placed
 * here are on the table when the player goes back.
 */
final class RouletteNumbersMenu extends BambooGui<BambooCasino> {

    private final RouletteMenu table;

    RouletteNumbersMenu(BambooCasino plugin, Player viewer, RouletteMenu table) {
        super(plugin, viewer, plugin.gui().string(RouletteMenu.MENU + ".numbers-title", "&8Roulette: numbers"), 6);
        this.table = table;
    }

    @Override
    protected void build() {
        GuiConfig g = plugin.gui();
        fillEmpty(GuiButton.filler(0, g.material(RouletteMenu.MENU + ".felt", Material.GREEN_STAINED_GLASS_PANE)));
        boolean american = plugin.settings().roulette() == Roulette.AMERICAN;
        if (american) {
            setButton(number(0, 3));
            setButton(number(Roulette.DOUBLE_ZERO, 5));
        } else {
            setButton(number(0, 4));
        }
        for (int n = 1; n <= 36; n++) setButton(number(n, 8 + n));

        for (int i = 45; i < 54; i++) setButton(GuiButton.filler(i, Material.BLACK_STAINED_GLASS_PANE));
        setButton(GuiButton.builder().slot(45).material(Material.ARROW).name(g.string(RouletteMenu.MENU + ".numbers-back", "&a← Back to the table"))
                .onClick(e -> navigate(() -> table)).build());
        setButton(GuiButton.builder().slot(49).material(Material.GOLD_INGOT)
                .name("&6&lOn the table: &e" + table.format(table.board.total()))
                .lore("&7Chip: &f" + table.format(table.chip()), "&8Change the chip on the table screen.").build());
    }

    private GuiButton number(int pocket, int slot) {
        GuiConfig g = plugin.gui();
        Spot spot = Spot.straight(pocket);
        double on = table.board.on(spot);
        Roulette.Color c = Roulette.color(pocket);
        Material m = g.material(RouletteMenu.MENU + ".pocket." + c.name().toLowerCase(Locale.ROOT), switch (c) {
            case RED -> Material.RED_CONCRETE;
            case BLACK -> Material.BLACK_CONCRETE;
            case GREEN -> Material.LIME_CONCRETE;
        });
        String color = c == Roulette.Color.RED ? "&c" : c == Roulette.Color.BLACK ? "&8" : "&a";
        ItemTemplate t = g.template(RouletteMenu.MENU + ".number", ItemTemplate.of(0, Material.STONE, "{color}&l{number}",
                "&7Pays &f35:1", "&7On this number: &e{on}", "", "&eLeft: place chip &7· &eRight: take back"));
        return t.withSlot(slot).toBuilder("color", color, "number", Roulette.label(pocket), "on", table.format(on))
                .material(m).amount(Math.max(1, Math.min(36, pocket))).glow(on > 0)
                .onLeft(e -> {
                    if (!table.spinning()) table.place(spot);
                })
                .onRight(e -> {
                    if (!table.spinning()) table.takeBack(spot);
                }).build();
    }

}
