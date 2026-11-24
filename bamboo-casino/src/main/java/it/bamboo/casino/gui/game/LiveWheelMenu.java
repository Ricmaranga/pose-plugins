package it.bamboo.casino.gui.game;

import it.bamboo.casino.BambooCasino;
import it.bamboo.casino.Game;
import it.bamboo.casino.engine.wheel.WheelLayout;
import it.bamboo.casino.gui.GameMenu;
import it.bamboo.casino.gui.Icons;
import it.bamboo.casino.live.LiveBet;
import it.bamboo.casino.live.LiveTable;
import it.bamboo.casino.live.LiveView;
import it.bamboo.casino.live.LiveWheel;
import it.bamboo.core.gui.GuiButton;
import it.bamboo.core.gui.GuiConfig;
import it.bamboo.core.gui.ItemTemplate;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * One player's view of the server-wide wheel: the same ring and the same light for everybody, the countdown, and a
 * head for every player who bet with their bet (and, once it stops, what they won). Closing it changes nothing: the
 * bet stays on the wheel and the result also comes in chat.
 * <pre>
 *  S S S S S S S S S
 *  S last · · [status] · · odds S
 *  S head head head head head head head S
 *  S head head head head head head head S
 *  S back · [your bet] · PLACE BET · · S
 *  S S S S S S S S S
 * </pre>
 */
public final class LiveWheelMenu extends GameMenu implements LiveView {

    public static final String MENU = "live-wheel";
    private static final int HISTORY = 10, STATUS = 13, ODDS = 16, BACK = 37, MINE = 39, PLACE = 41;
    private static final int[] PLAYERS = {19, 20, 21, 22, 23, 24, 25, 28, 29, 30, 31, 32, 33, 34};

    private final LiveWheel table;

    public LiveWheelMenu(BambooCasino plugin, Player viewer) {
        super(plugin, viewer, Game.WHEEL, Game.WHEEL.id(), plugin.settings().game(Game.WHEEL),
                title(plugin, MENU, "&8Live Wheel of Fortune"), 6);
        this.table = plugin.live().wheel();
    }

    @Override
    protected void build() {
        GuiConfig g = plugin.gui();
        fillEmpty(filler(WheelArt.MENU, Material.BLACK_STAINED_GLASS_PANE));
        WheelArt.paintRing(plugin, table.layout(), table.light(), this::put);
        setButton(GuiButton.builder().slot(HISTORY).material(Material.PAPER).name(g.string(WheelArt.MENU + ".history-name", "&eLast results"))
                .lore(WheelArt.history(plugin, table.history())).build());
        drawStatus();
        setButton(GuiButton.builder().slot(ODDS).material(Material.BOOK).name(g.string(WheelArt.MENU + ".odds-name", "&eWhat the wheel pays"))
                .lore(WheelArt.odds(plugin, table.layout())).build());
        drawPlayers();
        setButton(Icons.lobbyBack(g).withSlot(BACK).toBuilder(betPlaceholders()).onClick(e -> back()).build());
        drawMine();
        drawPlace();
    }

    private void drawStatus() {
        GuiConfig g = plugin.gui();
        Object[] ph = {"seconds", table.secondsLeft(), "players", table.bets().size(), "total", money(table.total())};
        ItemTemplate t;
        int amount = 1;
        boolean glow = false;
        switch (table.phase()) {
            case BETTING -> {
                t = g.template(MENU + ".status-betting", ItemTemplate.of(STATUS, Material.CLOCK, "&eBets close in &f{seconds}s",
                        "&7Players: &f{players}", "&7On the wheel: &f{total}"));
                amount = Math.max(1, Math.min(64, table.secondsLeft()));
            }
            case PLAYING -> t = g.template(MENU + ".status-spinning", ItemTemplate.of(STATUS, Material.CLOCK, "&e&lSpinning...",
                    "&7Players: &f{players}", "&7On the wheel: &f{total}"));
            case RESULT -> {
                WheelLayout.Segment r = table.result();
                ph = with(ph, "segment", r == null ? "" : r.name(), "pays", r == null ? "-" : WheelArt.pays(r));
                boolean won = r != null && r.multiplier() > 0;
                t = won ? g.template(MENU + ".status-win", ItemTemplate.of(STATUS, Material.EMERALD, "&a&l{segment}",
                        "&7Every bet pays &f{pays}&7.", "&7Next round in &f{seconds}s"))
                        : g.template(MENU + ".status-lose", ItemTemplate.of(STATUS, Material.COAL, "&7{segment}",
                        "&7No luck this time.", "&7Next round in &f{seconds}s"));
                glow = won;
            }
            default -> t = table.isOpen()
                    ? g.template(MENU + ".status-idle", ItemTemplate.of(STATUS, Material.NETHER_STAR, "&6&lLive Wheel of Fortune",
                    "&7Everyone watches the same wheel.", "&7Place a bet to start a round:", "&7others get a countdown to join."))
                    : g.template(MENU + ".status-over", ItemTemplate.of(STATUS, Material.NETHER_STAR, "&6&lThe live round is over",
                    "&7Play on your own from the lobby,", "&7or wait for the next live round."));
        }
        setButton(t.withSlot(STATUS).toBuilder(ph).amount(amount).glow(glow).build());
    }

    /** A head per bet, biggest first; the last place says how many more there are. */
    private void drawPlayers() {
        GuiConfig g = plugin.gui();
        List<LiveBet> bets = table.bets();
        int shown = bets.size() > PLAYERS.length ? PLAYERS.length - 1 : bets.size();
        for (int i = 0; i < shown; i++) put(PLAYERS[i], head(bets.get(i)));
        if (bets.size() > shown) {
            List<String> lore = new ArrayList<>();
            for (int i = shown; i < bets.size() && lore.size() < 15; i++) {
                LiveBet b = bets.get(i);
                lore.add("&7" + b.name() + ": &f" + money(b.amount()));
            }
            put(PLAYERS[PLAYERS.length - 1], Icons.named(new ItemStack(Material.PAPER),
                    g.string(MENU + ".more", "&7+{count} more").replace("{count}", String.valueOf(bets.size() - shown)), lore));
        }
    }

    private ItemStack head(LiveBet b) {
        GuiConfig g = plugin.gui();
        List<String> lore = new ArrayList<>();
        lore.add(g.string(MENU + ".head-bet", "&7Bet: &f{amount}").replace("{amount}", money(b.amount())));
        if (b.paid() >= 0) {
            lore.add(b.paid() > 0
                    ? g.string(MENU + ".head-won", "&aWon {amount}").replace("{amount}", money(b.paid()))
                    : g.string(MENU + ".head-lost", "&cLost"));
        }
        boolean me = b.player().equals(viewer.getUniqueId());
        return Icons.named(b.head(), (me ? "&a" : "&e") + b.name(), lore, 1, b.paid() > b.amount(), 0);
    }

    private void drawMine() {
        GuiConfig g = plugin.gui();
        LiveBet mine = table.bet(viewer.getUniqueId());
        ItemTemplate t = mine == null
                ? g.template(MENU + ".mine-none", ItemTemplate.of(MINE, Material.GOLD_NUGGET, "&7No bet this round",
                "&7Your next bet: &f{bet}", "&7Balance: &f{balance}"))
                : g.template(MENU + ".mine", ItemTemplate.of(MINE, Material.GOLD_INGOT, "&6&lYour bet: &e{mine}", "&7Balance: &f{balance}"));
        setButton(t.withSlot(MINE).toBuilder(with(betPlaceholders(), "mine", mine == null ? "-" : money(mine.amount()))).build());
    }

    private void drawPlace() {
        GuiConfig g = plugin.gui();
        if (table.takingBets()) {
            boolean has = table.bet(viewer.getUniqueId()) != null;
            ItemTemplate t = g.template(MENU + (has ? ".open-add" : ".open-place"), has
                    ? ItemTemplate.of(PLACE, Material.LIME_CONCRETE, "&a&lADD TO YOUR BET", "&7Choose how much.")
                    : ItemTemplate.of(PLACE, Material.LIME_CONCRETE, "&a&lPLACE A BET", "&7Choose how much."));
            setButton(t.withSlot(PLACE).toBuilder(betPlaceholders())
                    .onClick(e -> navigate(() -> new WheelBetMenu(plugin, viewer, table))).build());
        } else if (table.isOpen()) {
            setButton(g.template(MENU + ".closed", ItemTemplate.of(PLACE, Material.GRAY_CONCRETE, "&7Bets closed",
                    "&8Wait for the next round.")).withSlot(PLACE).toBuilder().build());
        } else {
            // The admin's round is over and the wheel is solo again.
            setButton(g.template(MENU + ".play-solo", ItemTemplate.of(PLACE, Material.LIME_CONCRETE, "&a&lPLAY ON YOUR OWN",
                    "&7The normal wheel of fortune.")).withSlot(PLACE).toBuilder()
                    .onClick(e -> navigate(() -> new WheelMenu(plugin, viewer))).build());
        }
    }

    // ------------------------------------------------------------------ LiveView

    @Override
    public LiveTable table() {
        return table;
    }

    @Override
    public void redraw() {
        refresh();
    }

    /** The light moved: only the ring changes. */
    @Override
    public void frame() {
        WheelArt.paintRing(plugin, table.layout(), table.light(), this::put);
    }
}
