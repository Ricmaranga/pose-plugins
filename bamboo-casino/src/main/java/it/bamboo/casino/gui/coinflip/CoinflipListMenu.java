package it.bamboo.casino.gui.coinflip;

import it.bamboo.casino.BambooCasino;
import it.bamboo.casino.Game;
import it.bamboo.casino.coinflip.CoinflipService.Offer;
import it.bamboo.casino.config.GuiConfig;
import it.bamboo.casino.gui.LobbyMenu;
import it.bamboo.core.gui.GuiButton;
import it.bamboo.core.gui.ItemTemplate;
import it.bamboo.core.gui.PaginatedGui;
import it.bamboo.core.util.Durations;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.List;

/** Open coinflips: click someone else's to accept it, your own to cancel it. Refreshed whenever the list changes. */
public final class CoinflipListMenu extends PaginatedGui<BambooCasino, Offer> {

    public static final String MENU = "coinflip-menu";

    public CoinflipListMenu(BambooCasino plugin, Player viewer, int page) {
        super(plugin, viewer, plugin.gui().string(MENU + ".title", "&8Coinflip"), 6, page);
    }

    @Override
    protected List<Offer> entries() {
        return plugin.coinflips().offers();
    }

    @Override
    protected GuiButton entryButton(Offer o, int slot) {
        GuiConfig g = plugin.gui();
        boolean mine = o.creator().equals(viewer.getUniqueId());
        long age = (System.currentTimeMillis() - o.created()) / 1000;
        long left = Math.max(0, plugin.settings().coinflip().expireMinutes() * 60L - age);
        ItemTemplate t = g.template(mine ? MENU + ".own-offer" : MENU + ".offer", mine
                ? ItemTemplate.of(0, Material.PLAYER_HEAD, "&eYour coinflip", "&7Bet: &f{amount}", "&7Expires in &f{left}", "", "&cClick to cancel (refund)")
                : ItemTemplate.of(0, Material.PLAYER_HEAD, "&e{player}", "&7Bet: &f{amount}", "&7Winner gets: &a{prize}", "", "&aClick to accept"));
        String amount = plugin.bank().format(o.currency(), o.amount());
        String prize = plugin.bank().format(o.currency(), o.amount() * 2 * (1 - plugin.settings().coinflip().tax()));
        GuiButton.Builder b = t.toBuilder("player", o.creatorName(), "amount", amount, "prize", prize, "left", Durations.formatSeconds(left))
                .slot(slot).skullOwner(Bukkit.getOfflinePlayer(o.creator()));
        String id = o.id();
        if (mine) b.onClick(e -> plugin.coinflips().cancel(viewer, id));
        else b.onClick(e -> {
            if (!viewer.hasPermission(Game.COINFLIP.permission())) {
                plugin.messages().send(viewer, "command.no-permission");
                return;
            }
            plugin.coinflips().accept(viewer, id);
        });
        return b.build();
    }

    @Override
    protected GuiButton emptyButton(int slot) {
        return plugin.gui().template(MENU + ".empty", ItemTemplate.of(0, Material.BARRIER, "&7No open coinflips",
                "&7Create one below!")).toBuilder().slot(slot).build();
    }

    @Override
    protected void decorate() {
        GuiConfig g = plugin.gui();
        int base = inventory.getSize() - 9;
        setButton(g.template("bet-bar.back", ItemTemplate.of(0, Material.ARROW, "&c← Casino", "&7Back to the casino lobby"))
                .withSlot(base).toBuilder().onClick(e -> navigate(() -> new LobbyMenu(plugin, viewer))).build());
        double tax = plugin.settings().coinflip().tax() * 100;
        setButton(g.template(MENU + ".create", ItemTemplate.of(0, Material.GOLD_BLOCK, "&a&lCreate a coinflip",
                        "&7Put a bet up: another player", "&7matches it and the coin decides.", "&7House tax: &f{tax}%"))
                .withSlot(base + 8).toBuilder("tax", it.bamboo.core.util.Numbers.format(tax)).onClick(e -> {
                    if (!viewer.hasPermission(Game.COINFLIP.permission())) {
                        plugin.messages().send(viewer, "command.no-permission");
                        return;
                    }
                    navigate(() -> new CoinflipCreateMenu(plugin, viewer));
                }).build());
    }
}
