package it.bamboo.casino.gui.game;

import it.bamboo.casino.BambooCasino;
import it.bamboo.casino.Game;
import it.bamboo.casino.config.GuiConfig;
import it.bamboo.casino.config.MachineStore;
import it.bamboo.casino.engine.slots.SlotMachine;
import it.bamboo.casino.engine.slots.SlotSymbol;
import it.bamboo.casino.gui.GameMenu;
import it.bamboo.casino.gui.Icons;
import it.bamboo.casino.session.Timeline;
import it.bamboo.core.gui.GuiButton;
import it.bamboo.core.gui.ItemTemplate;
import it.bamboo.core.text.Text;
import it.bamboo.core.util.Numbers;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * A slot machine.
 * <pre>
 *  row 0   pays  ·  ·  · [machine] ·  ·  · jackpot
 *  row 1   ·  ·  ▌ R1 R2 R3 ▐  ·  ·          (5 reels: columns 2-6)
 *  row 2   ·  ·  ▌ R1 R2 R3 ▐  ·  ·
 *  row 3   ·  ·  ▌ R1 R2 R3 ▐  ·  ·
 *  row 4   lamps · · · [result] · · · lamps
 *  row 5   bet bar ................ SPIN
 * </pre>
 * Spin: the result is drawn first; the reels then scroll down and stop left to right on it, and the winning cells glow.
 */
public final class SlotsMenu extends GameMenu {

    public static final String MENU = "slots-menu";
    private static final int FRAME_TICKS = 2;
    private static final int RESULT_SLOT = 40;

    private final MachineStore.Machine machine;
    private final SlotMachine engine;
    private final int[] columns;
    private final int[][] shown;
    private final boolean[][] lit;
    private final ItemStack[] icons;
    private final ItemStack[] litIcons;
    private Phase phase = Phase.IDLE;
    private String resultAmount = "";
    private String resultLines = "";
    private int lampStep;

    private enum Phase {IDLE, SPINNING, WON, LOST}

    public SlotsMenu(BambooCasino plugin, Player viewer, MachineStore.Machine machine) {
        super(plugin, viewer, Game.SLOTS, "slots:" + machine.id(), machine.settings(),
                title(plugin, MENU, "&8{machine}", "machine", machine.name()), 6);
        this.machine = machine;
        this.engine = machine.engine();
        this.columns = engine.reels() == 3 ? new int[]{3, 4, 5} : new int[]{2, 3, 4, 5, 6};
        this.shown = engine.spin(ThreadLocalRandom.current()); // something to look at before the first spin
        this.lit = new boolean[engine.reels()][SlotMachine.ROWS];
        int n = engine.symbols().size();
        icons = new ItemStack[n];
        litIcons = new ItemStack[n];
        for (int i = 0; i < n; i++) {
            SlotSymbol s = engine.symbol(i);
            List<String> lore = payLore(s);
            icons[i] = Icons.named(Icons.of(s.material(), Material.STONE), s.name(), lore, 1, false, s.customModelData());
            litIcons[i] = Icons.named(Icons.of(s.material(), Material.STONE), s.name(), lore, 1, true, s.customModelData());
        }
    }

    private List<String> payLore(SlotSymbol s) {
        List<String> lore = new ArrayList<>();
        GuiConfig g = plugin.gui();
        if (s.wild()) lore.add(g.string(MENU + ".wild-line", "&bWild: replaces any symbol"));
        if (s.scatter()) lore.add(g.string(MENU + ".scatter-line", "&eScatter: pays anywhere"));
        for (Map.Entry<Integer, Double> e : s.pays().entrySet()) {
            lore.add(Text.apply(g.string(MENU + ".pay-line", "&8{count}x &7→ &f{multiplier}"), "count", e.getKey(),
                    "multiplier", times(e.getValue())));
        }
        return lore;
    }

    @Override
    protected void build() {
        GuiConfig g = plugin.gui();
        Object[] ph = placeholders();
        // Background first: everything below draws over it.
        fillEmpty(GuiButton.filler(0, filler(MENU, Material.BLACK_STAINED_GLASS_PANE)));

        setButton(g.template(MENU + ".info", ItemTemplate.of(4, Material.GOLD_BLOCK, "{machine}",
                "&7Reels: &f{reels} &8· &7Lines: &f{lines}", "&7Bet: &f{min} &7- &f{max}", "",
                "&7Payouts are times your total bet.")).toBuilder(ph).customItem(Icons.of(machine.icon(), Material.GOLD_BLOCK)).build());
        setButton(GuiButton.builder().slot(0).material(Material.BOOK).name(g.string(MENU + ".paytable-name", "&ePay table"))
                .lore(paytable()).build());
        if (engine.jackpot() != null) {
            setButton(g.template(MENU + ".jackpot", ItemTemplate.of(8, Material.NETHER_STAR, "&6&lJACKPOT &e{jackpot}",
                    "&7A line of &f{jackpot_count} {jackpot_symbol}", "&7wins the whole pool.", "",
                    "&7Every spin adds &f{contribution}&7 of the bet.")).toBuilder(ph).glow(true).build());
        }

        for (int r = 0; r < engine.reels(); r++) drawReel(r);
        drawFrame();
        drawLamps();
        drawResult();
        drawBetBar(BOTTOM_BAR);
        playButton(MENU, BOTTOM_BAR.play(), ItemTemplate.of(0, Material.LIME_CONCRETE, "&a&lSPIN", "&7Bet: &e{bet}"), this::spin);
    }

    private Object[] placeholders() {
        SlotMachine.Jackpot jp = engine.jackpot();
        double pool = jp == null ? 0 : plugin.jackpots().pool(machine.id(), jp.seed());
        return with(betPlaceholders(), "machine", machine.name(), "reels", engine.reels(), "lines", engine.lines().size(),
                "jackpot", money(pool), "jackpot_count", jp == null ? 0 : jp.count(),
                "jackpot_symbol", jp == null ? "" : engine.symbol(jp.symbol()).name(),
                "contribution", jp == null ? "0%" : Numbers.format(jp.contribution() * 100) + "%");
    }

    private List<String> paytable() {
        List<String> lore = new ArrayList<>();
        for (SlotSymbol s : engine.symbols()) {
            if (s.pays().isEmpty()) continue;
            StringBuilder sb = new StringBuilder(s.name()).append("&7: ");
            boolean first = true;
            for (Map.Entry<Integer, Double> e : s.pays().entrySet()) {
                if (!first) sb.append("&8, ");
                sb.append("&f").append(e.getKey()).append("&7=&a").append(times(e.getValue()));
                first = false;
            }
            if (s.wild()) sb.append(" &b(wild)");
            if (s.scatter()) sb.append(" &e(anywhere)");
            lore.add(sb.toString());
        }
        lore.add("");
        lore.add(plugin.gui().string(MENU + ".paytable-footer", "&8Lines pay left to right."));
        return lore;
    }

    // ------------------------------------------------------------------ drawing

    private int slot(int reel, int row) {
        return (row + 1) * 9 + columns[reel];
    }

    private void drawReel(int r) {
        for (int row = 0; row < SlotMachine.ROWS; row++) {
            int sym = shown[r][row];
            put(slot(r, row), (lit[r][row] ? litIcons : icons)[sym].clone());
        }
    }

    private void drawFrame() {
        Material m = switch (phase) {
            case SPINNING -> lampStep % 2 == 0 ? Material.YELLOW_STAINED_GLASS_PANE : Material.ORANGE_STAINED_GLASS_PANE;
            case WON -> Material.LIME_STAINED_GLASS_PANE;
            default -> plugin.gui().material(MENU + ".frame", Material.GRAY_STAINED_GLASS_PANE);
        };
        int left = columns[0] - 1, right = columns[columns.length - 1] + 1;
        for (int row = 1; row <= 3; row++) {
            put(row * 9 + left, Icons.pane(m));
            put(row * 9 + right, Icons.pane(m));
        }
    }

    private void drawLamps() {
        GuiConfig g = plugin.gui();
        Material a = g.material(MENU + ".lamp-a", Material.YELLOW_STAINED_GLASS_PANE);
        Material b = g.material(MENU + ".lamp-b", Material.RED_STAINED_GLASS_PANE);
        for (int i = 0; i < 9; i++) {
            if (36 + i == RESULT_SLOT) continue;
            Material m = switch (phase) {
                case SPINNING -> (i + lampStep) % 2 == 0 ? a : b;
                case WON -> Material.LIME_STAINED_GLASS_PANE;
                default -> i % 2 == 0 ? a : b;
            };
            put(36 + i, Icons.pane(m));
        }
    }

    private void drawResult() {
        GuiConfig g = plugin.gui();
        ItemTemplate t = switch (phase) {
            case IDLE -> g.template(MENU + ".result-idle", ItemTemplate.of(0, Material.CLOCK, "&eGood luck!", "&7Press &aSPIN &7to play."));
            case SPINNING -> g.template(MENU + ".result-spinning", ItemTemplate.of(0, Material.CLOCK, "&e&lSpinning..."));
            case WON -> g.template(MENU + ".result-win", ItemTemplate.of(0, Material.EMERALD, "&a&lWIN {amount}", "{lines}"));
            case LOST -> g.template(MENU + ".result-lose", ItemTemplate.of(0, Material.COAL, "&7No win this time", "&7Try again!"));
        };
        setButton(t.withSlot(RESULT_SLOT).toBuilder(with(betPlaceholders(), "amount", resultAmount, "lines", resultLines))
                .glow(phase == Phase.WON).build());
    }

    // ------------------------------------------------------------------ the spin

    private void spin() {
        if (roundRunning()) return;
        if (!plugin.settings().game(Game.SLOTS).enabled() || !settings.enabled()) {
            plugin.messages().send(viewer, "game.disabled", "game", tableName());
            return;
        }
        if (!machine.permission().isEmpty() && !viewer.hasPermission(machine.permission())) {
            plugin.messages().send(viewer, "command.no-permission");
            return;
        }
        if (startRound(bet) == null) {
            refresh();
            return;
        }
        double wager = stake.amount();
        // Decide everything now; the animation only shows it.
        int[][] result = engine.spin(plugin.rng());
        SlotMachine.Evaluation eval = engine.evaluate(result);
        SlotMachine.Jackpot jp = engine.jackpot();
        double jackpotWon = 0;
        if (jp != null) {
            plugin.jackpots().add(machine.id(), jp.seed(), wager * jp.contribution());
            if (eval.jackpot()) jackpotWon = plugin.jackpots().take(machine.id(), jp.seed());
        }
        double payout = wager * eval.multiplier() + jackpotWon;
        double jackpotPaid = jackpotWon;

        for (boolean[] col : lit) java.util.Arrays.fill(col, false);
        phase = Phase.SPINNING;
        refresh();

        int reels = engine.reels();
        int firstStop = reels == 3 ? 10 : 8, gap = reels == 3 ? 4 : 3;
        int frames = firstStop + gap * (reels - 1);
        boolean[] stopped = new boolean[reels];
        Timeline t = new Timeline();
        for (int f = 1; f <= frames; f++) {
            int frame = f;
            t.then(FRAME_TICKS, () -> {
                lampStep++;
                ThreadLocalRandom r = ThreadLocalRandom.current();
                for (int reel = 0; reel < reels; reel++) {
                    if (stopped[reel]) continue;
                    if (frame >= firstStop + gap * reel) {
                        stopped[reel] = true;
                        shown[reel] = result[reel].clone();
                        sound("reel-stop", 0.8f + 0.15f * reel);
                    } else {
                        shown[reel][2] = shown[reel][1];
                        shown[reel][1] = shown[reel][0];
                        shown[reel][0] = engine.randomSymbol(reel, r);
                    }
                    drawReel(reel);
                }
                drawFrame();
                drawLamps();
            });
        }
        t.pause(4).onDone(() -> {
            for (int reel = 0; reel < reels; reel++) shown[reel] = result[reel].clone();
            markWins(result, eval);
            double paid = settle(payout);
            if (jackpotPaid > 0) {
                plugin.bank().broadcast("broadcast.jackpot", "player", viewer.getName(), "amount", money(jackpotPaid), "game", tableName());
                if (isWatching()) sound("jackpot");
            }
            phase = eval.isWin() ? Phase.WON : Phase.LOST;
            resultAmount = money(paid);
            resultLines = describe(eval, jackpotPaid);
            if (isWatching()) refresh();
        });
        animate(t);
    }

    private void markWins(int[][] grid, SlotMachine.Evaluation eval) {
        for (SlotMachine.LineWin w : eval.lines()) {
            int[] line = engine.lines().get(w.line());
            for (int r = 0; r < w.count() && r < line.length; r++) lit[r][line[r]] = true;
        }
        if (eval.scatter() != null) {
            for (int r = 0; r < grid.length; r++) {
                for (int row = 0; row < grid[r].length; row++) if (grid[r][row] == eval.scatter().symbol()) lit[r][row] = true;
            }
        }
    }

    private String describe(SlotMachine.Evaluation eval, double jackpot) {
        GuiConfig g = plugin.gui();
        List<String> lines = new ArrayList<>();
        for (SlotMachine.LineWin w : eval.lines()) {
            lines.add(Text.apply(g.string(MENU + ".win-line", "&7Line {line}: &f{count}x {symbol} &7= &a{multiplier}"),
                    "line", w.line() + 1, "count", w.count(), "symbol", engine.symbol(w.symbol()).name(), "multiplier", times(w.multiplier())));
        }
        if (eval.scatter() != null) {
            lines.add(Text.apply(g.string(MENU + ".win-scatter", "&7Scatter: &f{count}x {symbol} &7= &a{multiplier}"),
                    "count", eval.scatter().count(), "symbol", engine.symbol(eval.scatter().symbol()).name(),
                    "multiplier", times(eval.scatter().multiplier())));
        }
        if (jackpot > 0) lines.add(Text.apply(g.string(MENU + ".win-jackpot", "&6&lJACKPOT &e{amount}"), "amount", money(jackpot)));
        return String.join("\n", lines);
    }
}
