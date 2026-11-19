package it.bamboo.casino.engine.roulette;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** The chips a player has placed on the table for one spin. */
public final class BetBoard {

    /** One spot on the table: a bet type, plus the number for straight bets (-1 otherwise). */
    public record Spot(BetType type, int number) {
        public static Spot of(BetType type) {
            return new Spot(type, -1);
        }

        public static Spot straight(int pocket) {
            return new Spot(BetType.STRAIGHT, pocket);
        }

        public boolean wins(int pocket) {
            return type.wins(pocket, number);
        }
    }

    private final Map<Spot, Double> stakes = new LinkedHashMap<>();

    public void add(Spot spot, double amount) {
        if (amount <= 0) return;
        stakes.merge(spot, amount, Double::sum);
    }

    /** Takes up to {@code amount} off a spot; the spot disappears at zero. */
    public void remove(Spot spot, double amount) {
        Double cur = stakes.get(spot);
        if (cur == null) return;
        double left = cur - amount;
        if (left <= 1e-9) stakes.remove(spot);
        else stakes.put(spot, left);
    }

    public double on(Spot spot) {
        return stakes.getOrDefault(spot, 0.0);
    }

    public double total() {
        double sum = 0;
        for (double v : stakes.values()) sum += v;
        return sum;
    }

    public boolean isEmpty() {
        return stakes.isEmpty();
    }

    public void clear() {
        stakes.clear();
    }

    public Map<Spot, Double> stakes() {
        return Collections.unmodifiableMap(stakes);
    }

    public BetBoard copy() {
        BetBoard b = new BetBoard();
        b.stakes.putAll(stakes);
        return b;
    }

    /** Everything paid back when the ball lands in {@code pocket}, stakes of winning bets included. */
    public double returnFor(int pocket) {
        double sum = 0;
        for (Map.Entry<Spot, Double> e : stakes.entrySet()) {
            if (e.getKey().wins(pocket)) sum += e.getValue() * (e.getKey().type().payout() + 1);
        }
        return sum;
    }
}
