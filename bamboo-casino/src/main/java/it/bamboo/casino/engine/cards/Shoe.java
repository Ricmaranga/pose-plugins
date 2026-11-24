package it.bamboo.casino.engine.cards;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.Random;
import java.util.random.RandomGenerator;

/**
 * A shuffled shoe of N decks. Baccarat takes a fresh one every round; blackjack keeps one per player between rounds
 * (see {@link PlayerShoe}).
 */
public final class Shoe {

    /** The 52 cards, shared by every shoe (a shoe only holds references). */
    private static final List<Card> DECK;

    static {
        List<Card> d = new ArrayList<>(52);
        for (Suit s : Suit.values()) for (Rank r : Rank.values()) d.add(new Card(r, s));
        DECK = List.copyOf(d);
    }

    private final Deque<Card> cards;
    private final int decks;
    /** Null for a stacked shoe; a real shoe reshuffles itself instead of running out. */
    private final RandomGenerator rng;

    private Shoe(Deque<Card> cards, int decks, RandomGenerator rng) {
        this.cards = cards;
        this.decks = decks;
        this.rng = rng;
    }

    public static Shoe shuffled(int decks, RandomGenerator rng) {
        int n = Math.max(1, decks);
        Shoe s = new Shoe(new ArrayDeque<>(n * 52), n, rng);
        s.refill();
        return s;
    }

    /** A shoe that deals exactly these cards in this order (tests). */
    public static Shoe stacked(List<Card> order) {
        return new Shoe(new ArrayDeque<>(order), Math.max(1, (order.size() + 51) / 52), null);
    }

    private void refill() {
        List<Card> all = new ArrayList<>(decks * 52);
        for (int d = 0; d < decks; d++) all.addAll(DECK);
        Collections.shuffle(all, rng instanceof Random random ? random : Random.from(rng));
        cards.clear();
        cards.addAll(all);
    }

    /**
     * Next card. A stacked shoe that runs out throws. A real one that runs out in the middle of a round (only possible
     * with a small shoe and a very long round) is reshuffled, as a dealer would shuffle the discards back in.
     */
    public Card draw() {
        if (cards.isEmpty() && rng != null) refill();
        Card c = cards.pollFirst();
        if (c == null) throw new IllegalStateException("The shoe is empty");
        return c;
    }

    public int remaining() {
        return cards.size();
    }

    public int decks() {
        return decks;
    }

    /** Cards in the full shoe. */
    public int size() {
        return decks * 52;
    }

    /** Share of the shoe already dealt, 0 to 1. */
    public double dealtShare() {
        return 1 - remaining() / (double) size();
    }
}
