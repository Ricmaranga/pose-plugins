package it.bamboo.stocks.portfolio;

/**
 * What a trade costs or pays. A buy is rounded up and a sale down to what the currency can move (cents, or whole
 * units for whole-number currencies), so rounding never creates money. Pure.
 */
public final class TradeMath {

    /**
     * @param value  shares × price
     * @param fee    value × fee rate
     * @param total  a buy: value + fee, rounded up; a sale: value - fee, rounded down
     */
    public record Quote(long shares, double price, double value, double fee, double total) {
    }

    private TradeMath() {
    }

    public static Quote buy(double price, long shares, double feeRate, boolean whole) {
        double value = price * shares, fee = value * Math.max(0, feeRate);
        return new Quote(shares, price, value, fee, roundUp(value + fee, whole));
    }

    public static Quote sell(double price, long shares, double feeRate, boolean whole) {
        double value = price * shares, fee = value * Math.max(0, feeRate);
        return new Quote(shares, price, value, fee, roundDown(value - fee, whole));
    }

    /** The most shares (at most {@code cap}) that {@code money} pays for, fee included. */
    public static long affordable(double price, double feeRate, boolean whole, double money, long cap) {
        if (!(price > 0) || !(money > 0) || cap <= 0) return 0;
        double guess = Math.floor(money / (price * (1 + Math.max(0, feeRate))));
        long n = (long) Math.min(cap, guess);
        while (n > 0 && buy(price, n, feeRate, whole).total() > money + 1e-9) n--;
        return Math.max(0, n);
    }

    static double roundUp(double amount, boolean whole) {
        if (!(amount > 0)) return 0;
        return whole ? Math.ceil(amount - 1e-9) : Math.ceil(amount * 100 - 1e-6) / 100;
    }

    static double roundDown(double amount, boolean whole) {
        if (!(amount > 0)) return 0;
        return whole ? Math.floor(amount + 1e-9) : Math.floor(amount * 100 + 1e-6) / 100;
    }
}
