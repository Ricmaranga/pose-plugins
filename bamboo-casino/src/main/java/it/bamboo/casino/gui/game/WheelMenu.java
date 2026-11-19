package it.bamboo.casino.gui.game;

import it.bamboo.casino.BambooCasino;
import it.bamboo.casino.Game;
import it.bamboo.casino.config.GuiConfig;
import it.bamboo.casino.engine.wheel.WheelLayout;
import it.bamboo.casino.gui.GameMenu;
import it.bamboo.casino.gui.Icons;
import it.bamboo.casino.session.Timeline;
import it.bamboo.core.gui.GuiButton;
import it.bamboo.core.gui.ItemTemplate;
import it.bamboo.core.util.Numbers;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;

/**
 * Wheel of fortune: the segments run around the edge of the menu and a light chases around them, slowing down until
 * it stops on the winning cell. Bet controls are inside the ring.
 * <pre>
 *  S S S S S S S S S        S = a wheel cell (26 in all, clockwise from the top-left)
 *  S help · [result] · · S
 *  S legend legend ...    S
 *  S chip chip chip [bet] chip chip · S
 *  S back · · SPIN · · · S
 *  S S S S S S S S S
 * </pre>
 */
public final class WheelMenu extends GameMenu {

    public static final String MENU = "wheel-menu";
    /** The ring, clockwise from the top-left corner. */
    static final int[] RING = {0, 1, 2, 3, 4, 5, 6, 7, 8, 17, 26, 35, 44, 53, 52, 51, 50, 49, 48, 47, 46, 45, 36, 27, 18, 9};
    private static final BarSlots INNER_BAR = new BarSlots(37, new int[]{28, 29, 30, 32, 33}, 31, 40);
    private static final int RESULT = 13;
    private static final int HELP = 10;
    private static final int[] LEGEND = {19, 20, 21, 22, 23, 24, 25};

    private final WheelLayout wheel;
    private int light;
    private boolean lightOn;
    private String lastSegment;
    private double lastPaid = -1;

    public WheelMenu(BambooCasino plugin, Player viewer) {
        super(plugin, viewer, Game.WHEEL, Game.WHEEL.id(), plugin.settings().game(Game.WHEEL), title(plugin, MENU, "&8Wheel of Fortune"), 6);
        this.wheel = plugin.settings().wheel();
        this.light = plugin.rng().nextInt(RING.length);
    }

    @Override
    protected void build() {
        GuiConfig g = plugin.gui();
        fillEmpty(GuiButton.filler(0, filler(MENU, Material.BLACK_STAINED_GLASS_PANE)));
        for (int i = 0; i < RING.length; i++) drawCell(i, i == light && lightOn);

        setButton(g.template(MENU + ".help", ItemTemplate.of(HELP, Material.BOOK, "&eHow to play",
                "&7Spin the wheel: the light stops", "&7on one of the &f26 &7cells.", "&7Every cell has the same chance.", "",
                "&7You win your bet times the", "&7multiplier of the cell.")).toBuilder().build());
        drawResult();
        List<WheelLayout.Segment> segs = wheel.distinct();
        for (int i = 0; i < segs.size() && i < LEGEND.length; i++) {
            WheelLayout.Segment s = segs.get(i);
            int count = wheel.count(s.id());
            put(LEGEND[i], Icons.named(Icons.of(s.material(), Material.WHITE_CONCRETE), s.name(), List.of(
                    "&7Pays: &f" + (s.multiplier() <= 0 ? "-" : times(s.multiplier())),
                    "&7Chance: &f" + Numbers.format(100.0 * count / wheel.size()) + "% &8(" + count + "/" + wheel.size() + ")")));
        }
        drawBetBar(INNER_BAR);
        playButton(MENU, INNER_BAR.play(), ItemTemplate.of(0, Material.LIME_CONCRETE, "&a&lSPIN", "&7Bet: &e{bet}"), this::spin);
    }

    private void drawCell(int index, boolean lit) {
        WheelLayout.Segment s = wheel.cell(index);
        ItemStack item;
        if (lit) {
            item = Icons.named(new ItemStack(plugin.gui().material(MENU + ".light", Material.SEA_LANTERN)), s.name(), List.of(), 1, true, 0);
        } else {
            item = Icons.named(Icons.of(s.material(), Material.WHITE_CONCRETE), s.name(),
                    List.of("&7Pays: &f" + (s.multiplier() <= 0 ? "-" : times(s.multiplier()))), 1, s.multiplier() >= 5, 0);
        }
        put(RING[index], item);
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

        int n = RING.length;
        int steps = n + Math.floorMod(target - light, n);
        Timeline t = new Timeline();
        for (int i = 1; i <= steps; i++) {
            double progress = i / (double) steps;
            int delay = progress < 0.55 ? 1 : 1 + (int) Math.round(Math.pow((progress - 0.55) / 0.45, 2) * 7);
            float pitch = 2f - (float) progress;
            t.then(delay, () -> {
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
            lastPaid = settle(payout);
            if (isWatching()) refresh();
        });
        animate(t);
    }
}
