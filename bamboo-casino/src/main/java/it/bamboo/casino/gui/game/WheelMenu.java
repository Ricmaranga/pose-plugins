package it.bamboo.casino.gui.game;

import it.bamboo.casino.BambooCasino;
import it.bamboo.casino.Game;
import it.bamboo.casino.engine.wheel.WheelLayout;
import it.bamboo.casino.gui.GameMenu;
import it.bamboo.casino.gui.Icons;
import it.bamboo.casino.session.Timeline;
import it.bamboo.core.gui.GuiButton;
import it.bamboo.core.gui.GuiConfig;
import it.bamboo.core.gui.ItemTemplate;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Wheel of fortune, the wheel screen: the segments run around the edge of the menu and a light chases around them,
 * slowing down until it stops on the winning cell. The bet is chosen on its own screen ({@link WheelBetMenu}), so the
 * wheel stays uncluttered. The server-wide wheel is {@link LiveWheelMenu}.
 * <pre>
 *  S S S S S S S S S        S = a wheel cell (26 in all, clockwise from the top-left)
 *  S last · · [result] · · odds S
 *  S                       S
 *  S                       S
 *  S back · [bet] · SPIN · · S
 *  S S S S S S S S S
 * </pre>
 */
public final class WheelMenu extends GameMenu {

    public static final String MENU = WheelArt.MENU;
    static final int HISTORY = 10, RESULT = 13, ODDS = 16, BACK = 37, BET = 39, SPIN = 41;
    private static final int MAX_HISTORY = 10;

    private final WheelLayout wheel;
    private final Deque<WheelLayout.Segment> history = new ArrayDeque<>();
    private int light;
    private boolean lightOn;
    private String lastSegment;
    private double lastPaid = -1;
    /** The bet screen's SPIN: spin as soon as this screen is open again. */
    private boolean spinOnOpen;

    public WheelMenu(BambooCasino plugin, Player viewer) {
        super(plugin, viewer, Game.WHEEL, Game.WHEEL.id(), plugin.settings().game(Game.WHEEL), title(plugin, MENU, "&8Wheel of Fortune"), 6);
        this.wheel = plugin.settings().wheel();
        this.light = plugin.rng().nextInt(wheel.size());
    }

    @Override
    public void open() {
        // The bet screen changes the remembered bet.
        if (!roundRunning()) bet = plugin.lastBet(viewer, table, settings);
        super.open();
        if (spinOnOpen && isWatching()) {
            spinOnOpen = false;
            spin();
        }
    }

    /** Called by the bet screen's SPIN before it comes back here. */
    void spinWhenOpen() {
        spinOnOpen = true;
    }

    @Override
    protected void build() {
        GuiConfig g = plugin.gui();
        fillEmpty(filler(MENU, Material.BLACK_STAINED_GLASS_PANE));
        WheelArt.paintRing(plugin, wheel, lightOn ? light : -1, this::put);

        setButton(GuiButton.builder().slot(HISTORY).material(Material.PAPER).name(g.string(MENU + ".history-name", "&eLast results"))
                .lore(WheelArt.history(plugin, history)).build());
        drawResult();
        setButton(GuiButton.builder().slot(ODDS).material(Material.BOOK).name(g.string(MENU + ".odds-name", "&eWhat the wheel pays"))
                .lore(WheelArt.odds(plugin, wheel)).build());

        boolean spinning = roundRunning();
        if (spinning) setButton(GuiButton.filler(BACK, g.material("bet-bar.locked-filler", Material.GRAY_STAINED_GLASS_PANE)));
        else setButton(Icons.lobbyBack(g).withSlot(BACK).toBuilder(betPlaceholders()).onClick(e -> back()).build());
        GuiButton.Builder b = g.template(MENU + ".bet", ItemTemplate.of(BET, Material.GOLD_INGOT, "&6&lBet: &e{bet}",
                        "&7Balance: &f{balance}", "", "&eClick to change the bet"))
                .withSlot(BET).toBuilder(betPlaceholders());
        if (!spinning) b.onClick(e -> navigate(() -> new WheelBetMenu(plugin, viewer, this)));
        setButton(b.build());
        playButton(MENU, SPIN, ItemTemplate.of(0, Material.LIME_CONCRETE, "&a&lSPIN", "&7Bet: &e{bet}"), this::spin);
    }

    private void drawCell(int index, boolean lit) {
        put(WheelArt.RING[index], WheelArt.cell(plugin, wheel.cell(index), lit));
    }

    private void drawResult() {
        GuiConfig g = plugin.gui();
        ItemTemplate t;
        if (roundRunning()) t = g.template(MENU + ".result-spinning", ItemTemplate.of(0, Material.CLOCK, "&e&lSpinning..."));
        else if (lastSegment == null) t = g.template(MENU + ".result-idle", ItemTemplate.of(0, Material.NETHER_STAR, "&6&lWheel of Fortune",
                "&7Choose your bet and spin!"));
        else if (lastPaid > 0) t = g.template(MENU + ".result-win", ItemTemplate.of(0, Material.EMERALD, "&a&l{segment}", "&7You won &f{amount}&7!"));
        else t = g.template(MENU + ".result-lose", ItemTemplate.of(0, Material.COAL, "&7{segment}", "&7No luck this time."));
        setButton(t.withSlot(RESULT).toBuilder(with(betPlaceholders(), "segment", lastSegment == null ? "" : lastSegment,
                "amount", money(Math.max(0, lastPaid)))).glow(lastPaid > 0).build());
    }

    private void spin() {
        if (roundRunning()) return;
        if (!settings.enabled()) {
            plugin.messages().send(viewer, "game.disabled", "game", tableName());
            return;
        }
        if (startRound(bet) == null) {
            refresh();
            return;
        }
        int target = wheel.spin(plugin.rng());
        WheelLayout.Segment seg = wheel.cell(target);
        double payout = stake.amount() * seg.multiplier();
        lightOn = true;
        refresh();

        int n = wheel.size();
        int[] delays = wheel.spinDelays(light, target);
        Timeline t = new Timeline();
        for (int i = 0; i < delays.length; i++) {
            float pitch = 2f - (float) ((i + 1) / (double) delays.length);
            t.then(delays[i], () -> {
                drawCell(light, false);
                light = (light + 1) % n;
                drawCell(light, true);
                sound("tick", pitch);
            });
        }
        for (int blink = 0; blink < 3; blink++) {
            t.then(4, () -> drawCell(light, false)).then(4, () -> drawCell(light, true));
        }
        t.onDone(() -> {
            light = target;
            lastSegment = seg.name();
            history.addFirst(seg);
            while (history.size() > MAX_HISTORY) history.removeLast();
            lastPaid = settle(payout);
            if (isWatching()) refresh();
        });
        animate(t);
    }
}
