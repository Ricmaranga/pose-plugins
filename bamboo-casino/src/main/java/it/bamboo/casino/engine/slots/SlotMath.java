package it.bamboo.casino.engine.slots;

/**
 * Exact return-to-player of a {@link SlotMachine}, from its weights and pay table. Because every cell is drawn
 * independently, every line has the same distribution, so one line is enumerated (symbols^reels combinations)
 * and multiplied by the number of lines; the scatter count is a sum of per-cell coin flips (dynamic programming).
 */
public final class SlotMath {

    /**
     * @param rtp           share of the bet paid back on average, jackpot pool excluded (0.95 = 95%)
     * @param jackpotChance chance per spin of at least one jackpot line (0 without a jackpot)
     */
    public record Report(double rtp, double lineRtp, double scatterRtp, double jackpotChance) {
        /** Average spins per jackpot, or 0 when there is none. */
        public double spinsPerJackpot() {
            return jackpotChance <= 0 ? 0 : 1 / jackpotChance;
        }
    }

    private SlotMath() {
    }

    public static Report analyse(SlotMachine m) {
        int n = m.symbols().size();
        int reels = m.reels();
        int[] cells = new int[reels];
        double lineExpected = 0;
        double lineJackpot = 0;
        long combos = (long) Math.pow(n, reels);
        for (long code = 0; code < combos; code++) {
            long c = code;
            double p = 1;
            for (int r = 0; r < reels; r++) {
                cells[r] = (int) (c % n);
                c /= n;
                p *= m.probability(r, cells[r]);
                if (p == 0) break;
            }
            if (p == 0) continue;
            SlotMachine.LineWin w = m.evaluateLine(0, cells);
            if (w == null) continue;
            lineExpected += p * w.multiplier();
            if (w.jackpot()) lineJackpot += p;
        }
        double lineRtp = lineExpected * m.lines().size();

        double scatterRtp = 0;
        if (m.scatterIndex() >= 0) {
            int cellsTotal = reels * SlotMachine.ROWS;
            double[] dist = new double[cellsTotal + 1];
            dist[0] = 1;
            for (int r = 0; r < reels; r++) {
                double q = m.probability(r, m.scatterIndex());
                for (int row = 0; row < SlotMachine.ROWS; row++) {
                    for (int k = cellsTotal; k >= 0; k--) {
                        dist[k] = dist[k] * (1 - q) + (k > 0 ? dist[k - 1] * q : 0);
                    }
                }
            }
            SlotSymbol s = m.symbol(m.scatterIndex());
            for (int k = 1; k <= cellsTotal; k++) scatterRtp += dist[k] * s.pay(k);
        }

        // Lines share cells, so jackpot lines are not independent; 1 - (1 - p)^lines is close enough for a report.
        double jackpotChance = lineJackpot <= 0 ? 0 : 1 - Math.pow(1 - lineJackpot, m.lines().size());
        return new Report(lineRtp + scatterRtp, lineRtp, scatterRtp, jackpotChance);
    }
}
