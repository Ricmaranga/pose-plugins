package it.bamboo.stocks.market;

import java.util.random.RandomGenerator;

/**
 * How prices move: a random walk without memory (geometric Brownian motion), plus news that move a price at once.
 * <p>
 * Every move is drawn when it happens, so nothing in the past tells where a price goes next. With no drift the
 * expected price never changes, and news are as likely to push a price up as down by the same share: no way of
 * trading beats the market on average, and the fee makes trading cost a little. Pure: no Bukkit.
 */
public final class PriceModel {

    public static final double MIN_PRICE = 0.0001;
    public static final double MAX_PRICE = 1e12;

    private PriceModel() {
    }

    /**
     * The price {@code days} later: {@code price · exp((μ - σ²/2)·t + σ·√t·Z)}, whose expected value is
     * {@code price · (1 + drift)^(t / 365)}.
     *
     * @param volatility typical move in one day (0.03 = 3%)
     * @param drift      average change per year (0.05 = +5%; 0 = none)
     */
    public static double step(double price, double volatility, double drift, double days, RandomGenerator rng) {
        double sigma = Math.max(0, volatility);
        double mu = Math.log1p(Math.max(-0.99, drift)) / 365.0;
        double t = Math.max(0, days);
        if (t == 0) return clamp(price);
        return clamp(price * Math.exp((mu - sigma * sigma / 2) * t + sigma * Math.sqrt(t) * rng.nextGaussian()));
    }

    /** Chance of a news during {@code days} when a stock gets {@code perDay} news a day on average. */
    public static double newsChance(double perDay, double days) {
        return 1 - Math.exp(-Math.max(0, perDay) * Math.max(0, days));
    }

    /** A news move: a share between {@code min} and {@code max}, up or down with the same chance (0.08 = +8%). */
    public static double newsMove(double min, double max, RandomGenerator rng) {
        double lo = Math.max(0, Math.min(min, max)), hi = Math.min(0.9, Math.max(min, max));
        double m = lo + (Math.max(lo, hi) - lo) * rng.nextDouble();
        return rng.nextBoolean() ? m : -m;
    }

    public static double clamp(double price) {
        if (Double.isNaN(price)) return MIN_PRICE;
        return Math.max(MIN_PRICE, Math.min(MAX_PRICE, price));
    }
}
