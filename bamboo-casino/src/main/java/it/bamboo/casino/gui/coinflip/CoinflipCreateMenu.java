package it.bamboo.casino.gui.coinflip;

import it.bamboo.casino.BambooCasino;
import it.bamboo.casino.Game;
import it.bamboo.casino.coinflip.CoinflipService;
import it.bamboo.casino.config.GuiConfig;
import it.bamboo.casino.gui.GameMenu;
import it.bamboo.core.gui.GuiButton;
import it.bamboo.core.gui.ItemTemplate;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** Choose the amount of a new coinflip. Uses the usual bet bar; the bet is taken by {@link CoinflipService#create}. */
final class CoinflipCreateMenu extends GameMenu {

    private static final BarSlots BAR = new BarSlots(18, new int[]{19, 20, 21, 23, 24}, 22, 26);

    CoinflipCreateMenu(BambooCasino plugin, Player viewer) {
        super(plugin, viewer, Game.COINFLIP, CoinflipService.TABLE, plugin.settings().game(Game.COINFLIP),
                plugin.gui().string(CoinflipListMenu.MENU + ".create-title", "&8New coinflip"), 3);
    }

    @Override
    protected void build() {
        GuiConfig g = plugin.gui();
        fillEmpty(GuiButton.filler(0, filler(CoinflipListMenu.MENU, Material.BLACK_STAINED_GLASS_PANE)));
        setButton(g.template(CoinflipListMenu.MENU + ".create-info", ItemTemplate.of(4, Material.SUNFLOWER, "&e&lNew coinflip",
                "&7Your bet is held until someone", "&7accepts it, or refunded if you", "&7cancel it or it expires.")).toBuilder().build());
        drawBetBar(BAR);
        playButton(CoinflipListMenu.MENU + ".create", BAR.play(), ItemTemplate.of(0, Material.LIME_CONCRETE, "&a&lCreate",
                "&7Bet: &e{bet}"), () -> {
            if (plugin.coinflips().create(viewer, bet)) navigate(() -> new CoinflipListMenu(plugin, viewer, 0));
            else refresh();
        });
    }

    @Override
    protected void back() {
        navigate(() -> new CoinflipListMenu(plugin, viewer, 0));
    }
}
