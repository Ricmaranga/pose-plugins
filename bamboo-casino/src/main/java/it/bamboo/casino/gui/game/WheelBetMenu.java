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
import it.bamboo.core.gui.GuiConfig;
import it.bamboo.core.gui.ItemTemplate;
import it.bamboo.core.util.Numbers;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.List;

/**
 * The wheel's bet screen: chips, the amount and what every kind of cell pays. SPIN (solo) goes back to the wheel and
 * spins; PLACE BET (live) puts the bet on the shared wheel and goes back to it.
 * <pre>
 *  ·  ·  ·  · [help] ·  ·  ·  ·
 *  ·  ·  ·  ·  ·  ·  ·  ·  ·
 *  ·  what each kind of cell pays and how often   ·
 *  ·  ·  ·  · [live] ·  ·  ·  ·      (live: the countdown and your bet in this round)
 *  ·  ·  ·  ·  ·  ·  ·  ·  ·
 *  wheel chips chips chips [bet] chips chips · SPIN
 * </pre>
 */
public final class WheelBetMenu extends GameMenu implements LiveView {

    private static final int HELP = 4, LIVE = 31, WHEEL = 45;
    private static final BarSlots BAR = new BarSlots(-1, BOTTOM_BAR.chips(), BOTTOM_BAR.display(), BOTTOM_BAR.play());

    /** The wheel screen to go back to (solo), or null. */
    private final WheelMenu solo;
    /** The shared wheel (live), or null. */
    private final LiveWheel live;

    public WheelBetMenu(BambooCasino plugin, Player viewer, WheelMenu solo) {
        this(plugin, viewer, solo, null);
    }

    public WheelBetMenu(BambooCasino plugin, Player viewer, LiveWheel live) {
        this(plugin, viewer, null, live);
    }

    private WheelBetMenu(BambooCasino plugin, Player viewer, WheelMenu solo, LiveWheel live) {
        super(plugin, viewer, Game.WHEEL, Game.WHEEL.id(), plugin.settings().game(Game.WHEEL),
                plugin.gui().string(WheelArt.MENU + ".bet-title", "&8Wheel of Fortune: bet"), 6);
        this.solo = solo;
        this.live = live;
    }

    @Override
    protected void build() {
        GuiConfig g = plugin.gui();
        fillEmpty(filler(WheelArt.MENU, Material.BLACK_STAINED_GLASS_PANE));
        setButton(g.template(WheelArt.MENU + ".bet-help", ItemTemplate.of(HELP, Material.BOOK, "&6&lChoose your bet",
                "&7Chips: left-click adds, right-click", "&7takes off, shift = ten at once.",
                "&7Click the gold to type an amount.", "", "&7You win your bet times the", "&7cell the light stops on.")).toBuilder().build());

        WheelLayout wheel = live != null ? live.layout() : plugin.settings().wheel();
        List<WheelLayout.Segment> segs = wheel.distinct();
        int start = 18 + Math.max(1, (9 - Math.min(7, segs.size())) / 2);
        for (int i = 0; i < segs.size() && i < 7; i++) {
            WheelLayout.Segment s = segs.get(i);
            int count = wheel.count(s.id());
            put(start + i, Icons.named(Icons.of(s.material(), Material.WHITE_CONCRETE), s.name(), List.of(
                    "&7Pays: &f" + WheelArt.pays(s),
                    "&7Chance: &f" + Numbers.format(100.0 * count / wheel.size()) + "% &8(" + count + "/" + wheel.size() + " cells)"),
                    1, s.multiplier() >= 5, 0));
        }
        if (live != null) drawLiveStatus();

        setButton(g.template(WheelArt.MENU + ".to-wheel", ItemTemplate.of(WHEEL, Material.ARROW, "&a← Wheel", "&7Back to the wheel"))
                .withSlot(WHEEL).toBuilder().onClick(e -> back()).build());
        drawBetBar(BAR);
        drawPlay();
    }

    private void drawLiveStatus() {
        GuiConfig g = plugin.gui();
        LiveBet mine = live.bet(viewer.getUniqueId());
        Object[] ph = {"seconds", live.secondsLeft(), "mine", mine == null ? "-" : money(mine.amount()),
                "players", live.bets().size(), "total", money(live.total())};
        ItemTemplate t;
        if (live.phase() == LiveTable.Phase.BETTING) {
            t = g.template(LiveWheelMenu.MENU + ".bet-open", ItemTemplate.of(LIVE, Material.CLOCK, "&eBets close in &f{seconds}s",
                    "&7Your bet this round: &f{mine}", "&7Players: &f{players} &8· &7on the wheel: &f{total}"));
        } else if (live.takingBets()) {
            t = g.template(LiveWheelMenu.MENU + ".bet-first", ItemTemplate.of(LIVE, Material.NETHER_STAR, "&6&lLive wheel",
                    "&7Your bet starts the next round:", "&7everyone gets a countdown to join."));
        } else {
            t = g.template(LiveWheelMenu.MENU + ".bet-closed", ItemTemplate.of(LIVE, Material.BARRIER, "&cBets are closed",
                    "&7Wait for the next round.", "&7Your bet this round: &f{mine}"));
        }
        int amount = live.phase() == LiveTable.Phase.BETTING ? Math.max(1, Math.min(64, live.secondsLeft())) : 1;
        setButton(t.withSlot(LIVE).toBuilder(ph).amount(amount).build());
    }

    private void drawPlay() {
        GuiConfig g = plugin.gui();
        int slot = BAR.play();
        if (live == null) {
            setButton(g.template(WheelArt.MENU + ".play", ItemTemplate.of(0, Material.LIME_CONCRETE, "&a&lSPIN", "&7Bet: &e{bet}"))
                    .withSlot(slot).toBuilder(betPlaceholders()).onClick(e -> spin()).build());
            return;
        }
        if (!live.takingBets()) {
            setButton(g.template(LiveWheelMenu.MENU + ".closed", ItemTemplate.of(0, Material.GRAY_CONCRETE, "&7Bets closed",
                    "&8Wait for the next round.")).withSlot(slot).toBuilder().build());
            return;
        }
        LiveBet mine = live.bet(viewer.getUniqueId());
        ItemTemplate t = mine == null
                ? g.template(LiveWheelMenu.MENU + ".place", ItemTemplate.of(0, Material.LIME_CONCRETE, "&a&lPLACE BET", "&7Bet: &e{bet}"))
                : g.template(LiveWheelMenu.MENU + ".add", ItemTemplate.of(0, Material.LIME_CONCRETE, "&a&lADD &e{bet}",
                "&7You have &f{mine} &7on this round."));
        setButton(t.withSlot(slot).toBuilder(with(betPlaceholders(), "mine", mine == null ? "-" : money(mine.amount())))
                .onClick(e -> {
                    if (live.placeBet(viewer, bet)) navigate(() -> new LiveWheelMenu(plugin, viewer));
                    else refresh();
                }).build());
    }

    private void spin() {
        solo.spinWhenOpen();
        navigate(() -> solo);
    }

    /** Back to the wheel (the bet bar has no lobby button here). */
    @Override
    protected void back() {
        if (solo != null) navigate(() -> solo);
        else navigate(() -> new LiveWheelMenu(plugin, viewer));
    }

    @Override
    protected boolean betLocked() {
        return live != null && !live.takingBets();
    }

    // ------------------------------------------------------------------ LiveView

    @Override
    public LiveTable table() {
        return live;
    }

    @Override
    public void redraw() {
        refresh();
    }

    @Override
    public void frame() {
    }
}
