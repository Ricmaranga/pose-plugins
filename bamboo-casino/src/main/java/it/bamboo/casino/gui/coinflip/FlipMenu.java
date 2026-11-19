package it.bamboo.casino.gui.coinflip;

import it.bamboo.casino.BambooCasino;
import it.bamboo.casino.coinflip.CoinflipService;
import it.bamboo.casino.config.GuiConfig;
import it.bamboo.casino.gui.Icons;
import it.bamboo.core.gui.BambooGui;
import it.bamboo.core.gui.GuiButton;
import it.bamboo.core.gui.ItemTemplate;
import it.bamboo.core.item.ItemBuilder;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;

/**
 * One player's view of a coinflip being flipped: the two players left and right, the coin in the middle turning
 * between their heads. Both players watch the same {@link CoinflipService.Flip}; closing the view changes nothing.
 */
public final class FlipMenu extends BambooGui<BambooCasino> {

    private static final int LEFT = 11, COIN = 13, RIGHT = 15, POT = 22;

    private final CoinflipService.Flip flip;
    private final ItemStack creatorHead;
    private final ItemStack acceptorHead;

    public FlipMenu(BambooCasino plugin, Player viewer, CoinflipService.Flip flip) {
        super(plugin, viewer, plugin.gui().string(CoinflipListMenu.MENU + ".flip-title", "&8Coinflip"), 3);
        this.flip = flip;
        this.creatorHead = head(Bukkit.getOfflinePlayer(flip.offer().creator()), flip.offer().creatorName());
        this.acceptorHead = head(Bukkit.getOfflinePlayer(flip.acceptor()), flip.acceptorName());
    }

    private static ItemStack head(OfflinePlayer p, String name) {
        return ItemBuilder.of(Material.PLAYER_HEAD).skullOwner(p).name("&e" + name).build();
    }

    @Override
    protected void build() {
        GuiConfig g = plugin.gui();
        fillEmpty(GuiButton.filler(0, g.material(CoinflipListMenu.MENU + ".filler", Material.BLACK_STAINED_GLASS_PANE)));
        String bet = plugin.bank().format(flip.offer().currency(), flip.offer().amount());
        boolean over = flip.done();
        boolean creatorWon = over && flip.creatorWins();
        boolean acceptorWon = over && !flip.creatorWins();
        put(LEFT, Icons.named(creatorHead, "&e" + flip.offer().creatorName(), List.of("&7Bet: &f" + bet,
                creatorWon ? "&a&lWINNER" : ""), 1, creatorWon, 0));
        put(RIGHT, Icons.named(acceptorHead, "&e" + flip.acceptorName(), List.of("&7Bet: &f" + bet,
                acceptorWon ? "&a&lWINNER" : ""), 1, acceptorWon, 0));
        ItemStack face = flip.showingCreator() ? creatorHead : acceptorHead;
        String name = over ? g.string(CoinflipListMenu.MENU + ".winner", "&a&l{player} wins!")
                .replace("{player}", flip.creatorWins() ? flip.offer().creatorName() : flip.acceptorName())
                : g.string(CoinflipListMenu.MENU + ".flipping", "&e&lFlipping...");
        put(COIN, Icons.named(face, name, List.of(), 1, over, 0));
        setButton(g.template(CoinflipListMenu.MENU + ".pot", ItemTemplate.of(POT, Material.GOLD_INGOT, "&6Pot: &e{pot}",
                "&7Winner gets &a{prize} &8(after tax)")).toBuilder(
                "pot", plugin.bank().format(flip.offer().currency(), flip.pot()),
                "prize", plugin.bank().format(flip.offer().currency(), flip.prize())).build());
    }

    private void put(int slot, ItemStack item) {
        buttons.remove(slot);
        inventory.setItem(slot, item);
    }

    /** Called by the flip on every turn of the coin. */
    public void redraw() {
        if (viewer.isOnline() && viewer.getOpenInventory().getTopInventory() == inventory) refresh();
    }

    public void sound(String event) {
        if (viewer.isOnline() && viewer.getOpenInventory().getTopInventory() == inventory) plugin.settings().sound(event).play(viewer);
    }
}
