package it.bamboo.casino.engine.slots;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.random.RandomGenerator;

/**
 * A slot machine: 3 or 5 reels, always 3 visible rows. Every visible cell is drawn independently from its reel's
 * weights, which keeps the maths exact (see {@link SlotMath}) and the config simple (no reel strips to write).
 * Pure logic; the menu resolves materials.
 */
public final class SlotMachine {

    public static final int ROWS = 3;

    /** Progressive jackpot: the line win of {@code symbol} with at least {@code count} also pays the pool. */
    public record Jackpot(int symbol, int count, double seed, double contribution) {
    }

    /** A paying line. {@code multiplier} is the share of the total bet it pays (the jackpot pool comes on top). */
    public record LineWin(int line, int symbol, int count, double multiplier, boolean jackpot) {
    }

    public record ScatterWin(int symbol, int count, double multiplier) {
    }

    public record Evaluation(List<LineWin> lines, ScatterWin scatter) {
        public double multiplier() {
            double m = scatter == null ? 0 : scatter.multiplier();
            for (LineWin w : lines) m += w.multiplier();
            return m;
        }

        public boolean jackpot() {
            for (LineWin w : lines) if (w.jackpot()) return true;
            return false;
        }

        public boolean isWin() {
            return !lines.isEmpty() || scatter != null;
        }
    }

    private final String id;
    private final int reels;
    private final List<int[]> lines;
    private final List<SlotSymbol> symbols;
    private final int wild;
    private final int scatter;
    private final Jackpot jackpot;
    private final int[] reelTotals;

    /**
     * @throws IllegalArgumentException with a message for the admin when the definition is unusable
     */
    public SlotMachine(String id, int reels, List<int[]> lines, List<SlotSymbol> symbols, Jackpot jackpot) {
        if (reels != 3 && reels != 5) throw new IllegalArgumentException("reels must be 3 or 5");
        if (symbols.size() < 2) throw new IllegalArgumentException("needs at least 2 symbols");
        if (lines.isEmpty()) throw new IllegalArgumentException("needs at least 1 line");
        for (int[] line : lines) {
            if (line.length != reels) throw new IllegalArgumentException("every line needs " + reels + " rows (one per reel)");
            for (int r : line) if (r < 0 || r >= ROWS) throw new IllegalArgumentException("line rows must be 0, 1 or 2");
        }
        int w = -1, s = -1;
        for (int i = 0; i < symbols.size(); i++) {
            SlotSymbol sym = symbols.get(i);
            if (sym.weights().length != reels) throw new IllegalArgumentException("symbol " + sym.id() + " needs " + reels + " weights");
            if (sym.wild() && sym.scatter()) throw new IllegalArgumentException("symbol " + sym.id() + " can't be wild and scatter");
            if (sym.wild()) {
                if (w >= 0) throw new IllegalArgumentException("only one wild symbol is allowed");
                w = i;
            }
            if (sym.scatter()) {
                if (s >= 0) throw new IllegalArgumentException("only one scatter symbol is allowed");
                s = i;
            }
        }
        int[] totals = new int[reels];
        for (int r = 0; r < reels; r++) {
            for (SlotSymbol sym : symbols) totals[r] += Math.max(0, sym.weights()[r]);
            if (totals[r] <= 0) throw new IllegalArgumentException("reel " + (r + 1) + " has no symbol with a weight above 0");
        }
        if (jackpot != null && (jackpot.symbol() < 0 || jackpot.symbol() >= symbols.size()))
            throw new IllegalArgumentException("unknown jackpot symbol");
        this.id = id;
        this.reels = reels;
        this.lines = List.copyOf(lines);
        this.symbols = List.copyOf(symbols);
        this.wild = w;
        this.scatter = s;
        this.jackpot = jackpot;
        this.reelTotals = totals;
    }

    // ------------------------------------------------------------------ spinning

    /** {@code grid[reel][row]} of symbol indexes. */
    public int[][] spin(RandomGenerator rng) {
        int[][] grid = new int[reels][ROWS];
        for (int r = 0; r < reels; r++) for (int row = 0; row < ROWS; row++) grid[r][row] = randomSymbol(r, rng);
        return grid;
    }

    public int randomSymbol(int reel, RandomGenerator rng) {
        int roll = rng.nextInt(reelTotals[reel]);
        for (int i = 0; i < symbols.size(); i++) {
            roll -= Math.max(0, symbols.get(i).weights()[reel]);
            if (roll < 0) return i;
        }
        return symbols.size() - 1;
    }

    public double probability(int reel, int symbol) {
        return Math.max(0, symbols.get(symbol).weights()[reel]) / (double) reelTotals[reel];
    }

    // ------------------------------------------------------------------ evaluation

    public Evaluation evaluate(int[][] grid) {
        List<LineWin> wins = new ArrayList<>();
        int[] cells = new int[reels];
        for (int l = 0; l < lines.size(); l++) {
            int[] line = lines.get(l);
            for (int r = 0; r < reels; r++) cells[r] = grid[r][line[r]];
            LineWin w = evaluateLine(l, cells);
            if (w != null) wins.add(w);
        }
        ScatterWin sw = null;
        if (scatter >= 0) {
            int count = 0;
            for (int[] reel : grid) for (int c : reel) if (c == scatter) count++;
            double m = symbols.get(scatter).pay(count);
            if (m > 0) sw = new ScatterWin(scatter, count, m);
        }
        return new Evaluation(Collections.unmodifiableList(wins), sw);
    }

    /**
     * Left-to-right line pay. The wild stands in for every symbol except the scatter; a run of wilds pays as wilds
     * when that is worth more.
     */
    LineWin evaluateLine(int lineIndex, int[] cells) {
        int leadingWilds = 0;
        while (wild >= 0 && leadingWilds < cells.length && cells[leadingWilds] == wild) leadingWilds++;
        double wildPay = wild >= 0 && leadingWilds > 0 ? symbols.get(wild).pay(leadingWilds) : 0;

        int target = leadingWilds < cells.length ? cells[leadingWilds] : -1;
        double targetPay = 0;
        int count = 0;
        if (target >= 0 && target != scatter) {
            while (count < cells.length && (cells[count] == target || cells[count] == wild)) count++;
            targetPay = symbols.get(target).pay(count);
        }
        if (targetPay <= 0 && wildPay <= 0) return null;
        boolean useTarget = targetPay >= wildPay;
        int sym = useTarget ? target : wild;
        int n = useTarget ? count : leadingWilds;
        boolean jp = jackpot != null && sym == jackpot.symbol() && n >= jackpot.count();
        return new LineWin(lineIndex, sym, n, useTarget ? targetPay : wildPay, jp);
    }

    // ------------------------------------------------------------------ accessors

    public String id() {
        return id;
    }

    public int reels() {
        return reels;
    }

    public List<int[]> lines() {
        return lines;
    }

    public List<SlotSymbol> symbols() {
        return symbols;
    }

    public SlotSymbol symbol(int index) {
        return symbols.get(index);
    }

    public int wildIndex() {
        return wild;
    }

    public int scatterIndex() {
        return scatter;
    }

    public Jackpot jackpot() {
        return jackpot;
    }
}
