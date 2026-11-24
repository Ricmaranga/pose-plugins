package it.bamboo.stocks.market;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

/** A listed company: its current price, its past prices and its latest news. Main thread only. */
public final class Stock {

    /** A headline that moved the price by {@code move} (0.08 = +8%) at {@code time}. */
    public record News(long time, String headline, double move) {
    }

    public static final int NEWS_KEPT = 5;

    private StockSpec spec;
    private final PriceHistory history;
    private final Deque<News> news = new ArrayDeque<>();
    private double price;
    /** When the price last moved (epoch ms). */
    private long moved;

    public Stock(StockSpec spec, PriceHistory history, double price, long moved) {
        this.spec = spec;
        this.history = history;
        this.price = PriceModel.clamp(price);
        this.moved = moved;
    }

    public String id() {
        return spec.id();
    }

    public String name() {
        return spec.name();
    }

    public StockSpec spec() {
        return spec;
    }

    void spec(StockSpec spec) {
        this.spec = spec;
    }

    public double price() {
        return price;
    }

    public long moved() {
        return moved;
    }

    public PriceHistory history() {
        return history;
    }

    /** Newest first. */
    public List<News> news() {
        return List.copyOf(news);
    }

    /** Change since {@code time}, as a share (0.05 = +5%); since the first price when the history is shorter. */
    public double changeSince(long time) {
        double then = history.priceAt(time);
        return then > 0 ? price / then - 1 : 0;
    }

    /** The price is {@code newPrice} from {@code time} on. */
    void move(long time, double newPrice) {
        price = PriceModel.clamp(newPrice);
        moved = Math.max(moved, time);
        history.record(time, price);
    }

    /** Restarts the clock without moving the price (the market was paused). */
    void resetClock(long time) {
        moved = time;
    }

    void addNews(News n) {
        news.addFirst(n);
        while (news.size() > NEWS_KEPT) news.removeLast();
    }

    /** Loading saved news, oldest last. */
    void loadNews(List<News> saved) {
        news.clear();
        for (News n : saved) {
            if (news.size() >= NEWS_KEPT) break;
            news.addLast(n);
        }
    }
}
