package it.bamboo.stocks.portfolio;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * The shares one player holds, what they paid for them (fees included), and their totals. A sale takes its part
 * of the cost at the average price paid, so the profit of every sale is known. Main thread only.
 */
public final class Portfolio {

    /** Shares of one company and what they cost in total. */
    public static final class Holding {
        private long shares;
        private double cost;

        public Holding(long shares, double cost) {
            this.shares = shares;
            this.cost = cost;
        }

        public long shares() {
            return shares;
        }

        public double cost() {
            return cost;
        }

        public double averageCost() {
            return shares <= 0 ? 0 : cost / shares;
        }
    }

    private final UUID owner;
    private final Map<String, Holding> holdings = new LinkedHashMap<>();
    /** Profit made by sales: what they paid minus what the shares sold had cost. */
    private double realized;
    private double fees;
    private long trades;

    public Portfolio(UUID owner) {
        this.owner = owner;
    }

    public UUID owner() {
        return owner;
    }

    /** Stock id → holding, in the order they were bought. */
    public Map<String, Holding> holdings() {
        return Collections.unmodifiableMap(holdings);
    }

    public long shares(String stock) {
        Holding h = holdings.get(stock);
        return h == null ? 0 : h.shares;
    }

    public Holding holding(String stock) {
        return holdings.get(stock);
    }

    public double realized() {
        return realized;
    }

    public double fees() {
        return fees;
    }

    public long trades() {
        return trades;
    }

    /** {@code shares} bought for {@code paid} in total, of which {@code fee} was the fee. */
    public void bought(String stock, long shares, double paid, double fee) {
        Holding h = holdings.computeIfAbsent(stock, k -> new Holding(0, 0));
        h.shares += shares;
        h.cost += paid;
        fees += fee;
        trades++;
    }

    /**
     * {@code shares} sold for {@code received} after a {@code fee}.
     *
     * @return what the shares sold had cost (for the profit, and for {@link #undoSale})
     */
    public double sold(String stock, long shares, double received, double fee) {
        Holding h = holdings.get(stock);
        if (h == null || shares <= 0 || shares > h.shares) throw new IllegalArgumentException("Not enough shares");
        double basis = shares == h.shares ? h.cost : h.cost * shares / h.shares;
        h.shares -= shares;
        h.cost -= basis;
        if (h.shares == 0) holdings.remove(stock);
        realized += received - basis;
        fees += fee;
        trades++;
        return basis;
    }

    /** Puts back a sale whose payment failed. */
    public void undoSale(String stock, long shares, double basis, double received, double fee) {
        Holding h = holdings.computeIfAbsent(stock, k -> new Holding(0, 0));
        h.shares += shares;
        h.cost += basis;
        realized -= received - basis;
        fees -= fee;
        trades--;
    }

    /** Loading from the player's file. */
    void load(String stock, long shares, double cost) {
        if (shares > 0) holdings.put(stock, new Holding(shares, Math.max(0, cost)));
    }

    void loadTotals(double realized, double fees, long trades) {
        this.realized = realized;
        this.fees = fees;
        this.trades = trades;
    }
}
