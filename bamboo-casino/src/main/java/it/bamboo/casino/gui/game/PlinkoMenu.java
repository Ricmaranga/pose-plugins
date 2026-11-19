package it.bamboo.casino.gui.game;

import it.bamboo.casino.BambooCasino;
import it.bamboo.casino.Game;
import it.bamboo.casino.config.GuiConfig;
import it.bamboo.casino.engine.plinko.PlinkoBoard;
import it.bamboo.casino.gui.GameMenu;
import it.bamboo.casino.gui.Icons;
import it.bamboo.casino.session.Timeline;
import it.bamboo.core.gui.GuiButton;
import it.bamboo.core.gui.ItemTemplate;
import it.bamboo.core.util.Numbers;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Plinko.
 * <pre>
 *  row 0   help  ·  ·  ·  ●  ·  ·  · board      the ball starts in the middle
 *  rows 1-3   pegs; the ball bounces one column left or right per row
 *  row 4   the 9 bins with their multipliers
 *  row 5   bet bar · risk · DROP
 * </pre>
 */
public final class PlinkoMenu extends GameMenu {

    public static final String MENU = "plinko-menu";
    private static final int ROWS = 4; // rows the ball falls through (the last one is the bins)
    private static final int BINS_ROW = 36;
    private static final int RISK = 52;
    private static final int FALL_TICKS = 6;

    private String boardId;
    private int ballRow = -1, ballCol = PlinkoBoard.START;
    private int landed = -1;
    private double lastPaid = -1;

    public PlinkoMenu(BambooCasino plugin, Player viewer) {
        super(plugin, viewer, Game.PLINKO, Game.PLINKO.id(), plugin.settings().game(Game.PLINKO), title(plugin, MENU, "&8Plinko"), 6);
        this.boardId = plugin.settings().plinko().keySet().iterator().next();
    }

    private PlinkoBoard board() {
        PlinkoBoard b = plugin.settings().plinko().get(boardId);
        if (b == null) {
            boardId = plugin.settings().plinko().keySet().iterator().next();
            b = plugin.settings().plinko().get(boardId);
        }
        return b;
    }

    @Override
    protected void build() {
        GuiConfig g = plugin.gui();
        PlinkoBoard b = board();
        fillEmpty(GuiButton.filler(0, filler(MENU, Material.BLACK_STAINED_GLASS_PANE)));
        for (int row = 1; row < ROWS; row++) for (int col = 0; col < 9; col++) drawCell(row, col);
        drawCell(0, PlinkoBoard.START);
        for (int i = 0; i < PlinkoBoard.BINS; i++) drawBin(i, i == landed && !roundRunning());
        if (ballRow >= 0) drawBall();

        setButton(g.template(MENU + ".help", ItemTemplate.of(0, Material.BOOK, "&eHow to play",
                "&7Drop the ball: it bounces down", "&7the pegs and lands in a bin.", "",
                "&7You win your bet times the bin's", "&7multiplier. The edges pay the most", "&7and are the hardest to reach.")).toBuilder().build());
        setButton(g.template(MENU + ".board", ItemTemplate.of(8, Material.PAPER, "{board}", "&7Top prize: &f{max}",
                "&7Return: &f{rtp}%")).toBuilder("board", b.name(), "max", times(b.maxMultiplier()),
                "rtp", Numbers.format(b.rtp() * 100)).build());
        if (lastPaid >= 0 && !roundRunning()) {
            setButton(g.template(MENU + ".result", ItemTemplate.of(0, lastPaid > 0 ? Material.EMERALD : Material.COAL,
                    "&f{multiplier} &7→ &a{amount}")).withSlot(4).toBuilder("multiplier", times(b.multiplier(Math.max(0, landed))),
                    "amount", money(lastPaid)).glow(lastPaid > 0).build());
        }

        drawBetBar(BOTTOM_BAR);
        List<String> names = new ArrayList<>();
        for (PlinkoBoard p : plugin.settings().plinko().values()) names.add((p.id().equals(boardId) ? "&a▶ " : "&8  ") + p.name());
        GuiButton.Builder risk = g.template(MENU + ".risk", ItemTemplate.of(RISK, Material.COMPARATOR, "&eRisk: {board}", "{boards}", "",
                "&eClick to change")).toBuilder("board", b.name(), "boards", String.join("\n", names));
        if (!roundRunning()) risk.onClick(e -> {
            List<String> ids = new ArrayList<>(plugin.settings().plinko().keySet());
            boardId = ids.get((ids.indexOf(boardId) + 1) % ids.size());
            landed = -1;
            lastPaid = -1;
            sound("chip");
            refresh();
        });
        setButton(risk.build());
        playButton(MENU, BOTTOM_BAR.play(), ItemTemplate.of(0, Material.LIME_CONCRETE, "&a&lDROP", "&7Bet: &e{bet}"), this::drop);
    }

    private static boolean peg(int row, int col) {
        return row >= 1 && row < ROWS && (row % 2 == 1 ? col % 2 == 1 : col % 2 == 0);
    }

    private void drawCell(int row, int col) {
        GuiConfig g = plugin.gui();
        int slot = row * 9 + col;
        if (peg(row, col)) put(slot, Icons.pane(g.material(MENU + ".peg", Material.WHITE_STAINED_GLASS_PANE)));
        else put(slot, Icons.pane(g.material(MENU + ".board-background", Material.GRAY_STAINED_GLASS_PANE)));
    }

    private void drawBin(int bin, boolean glow) {
        PlinkoBoard b = board();
        double m = b.multiplier(bin);
        GuiConfig g = plugin.gui();
        Material mat = m >= 10 ? g.material(MENU + ".bin.top", Material.RED_CONCRETE)
                : m >= 3 ? g.material(MENU + ".bin.high", Material.ORANGE_CONCRETE)
                : m >= 1.5 ? g.material(MENU + ".bin.mid", Material.YELLOW_CONCRETE)
                : m >= 1 ? g.material(MENU + ".bin.even", Material.LIME_CONCRETE)
                : g.material(MENU + ".bin.low", Material.LIGHT_GRAY_CONCRETE);
        put(BINS_ROW + bin, Icons.named(new ItemStack(mat), (m >= 1 ? "&a" : "&7") + "&l" + times(m),
                List.of("&7Chance: &f" + Numbers.format(b.chance(bin) * 100) + "%"), 1, glow, 0));
    }

    private void drawBall() {
        ItemStack ball = Icons.named(new ItemStack(plugin.gui().material(MENU + ".ball", Material.SNOWBALL)), "&f●", List.of(), 1, true, 0);
        put(ballRow * 9 + ballCol, ball);
    }

    private void drop() {
        if (roundRunning()) return;
        if (!settings.enabled()) {
            plugin.messages().send(viewer, "game.disabled", "game", tableName());
            return;
        }
        PlinkoBoard b = board();
        if (startRound(bet) == null) {
            refresh();
            return;
        }
        int bin = b.drop(plugin.rng());
        int[] path = PlinkoBoard.path(bin, ROWS, plugin.rng());
        double payout = stake.amount() * b.multiplier(bin);
        landed = -1;
        ballRow = 0;
        ballCol = PlinkoBoard.START;
        refresh();
        sound("bounce", 0.7f);

        Timeline t = new Timeline();
        for (int step = 0; step < path.length; step++) {
            int row = step + 1, col = path[step];
            float pitch = 0.8f + 0.25f * step;
            t.then(FALL_TICKS, () -> {
                // Put back what the ball covered, then move it.
                if (ballRow == 0) drawCell(0, PlinkoBoard.START);
                else if (ballRow < ROWS) drawCell(ballRow, ballCol);
                else drawBin(ballCol, false);
                ballRow = row;
                ballCol = col;
                drawBall();
                sound("bounce", pitch);
            });
        }
        t.then(6, () -> {
            ballRow = -1;
            drawBin(bin, true);
        }).pause(4);
        t.onDone(() -> {
            ballRow = -1;
            landed = bin;
            lastPaid = settle(payout);
            if (isWatching()) refresh();
        });
        animate(t);
    }
}
