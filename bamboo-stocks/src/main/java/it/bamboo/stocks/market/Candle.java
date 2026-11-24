package it.bamboo.stocks.market;

/**
 * The prices of one period: the first, highest, lowest and last one. {@code start} is when the period begins
 * (epoch milliseconds).
 */
public record Candle(long start, double open, double high, double low, double close) {

    /** This period with one more price in it, which becomes its close. */
    public Candle with(double price) {
        return new Candle(start, open, Math.max(high, price), Math.min(low, price), price);
    }

    /** This period and a later one, as a single period starting here. */
    public Candle merge(Candle later) {
        return new Candle(start, open, Math.max(high, later.high), Math.min(low, later.low), later.close);
    }

    /** The same prices for a period starting at {@code newStart}. */
    public Candle at(long newStart) {
        return new Candle(newStart, open, high, low, close);
    }
}
