package it.bamboo.casino.engine.cards;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.Random;
import java.util.random.RandomGenerator;

/**
 * A freshly shuffled shoe of N decks. Every round gets a new shoe, so card counting is pointless and a round never
 * depends on what happened in an earlier one.
 */
public final class Shoe {

    private final Deque<Card> cards;

    private Shoe(Deque<Card> cards) {
        this.cards = cards;
    }

    public static Shoe shuffled(int decks, RandomGenerator rng) {
        List<Card> all = new ArrayList<>(Math.max(1, decks) * 52);
        for (int d = 0; d < Math.max(1, decks); d++) {
            for (Suit s : Suit.values()) for (Rank r : Rank.values()) all.add(new Card(r, s));
        }
        Collections.shuffle(all, rng instanceof Random random ? random : Random.from(rng));
        return new Shoe(new ArrayDeque<>(all));
    }

    /** A shoe that deals exactly these cards in this order (tests). */
    public static Shoe stacked(List<Card> order) {
        return new Shoe(new ArrayDeque<>(order));
    }

    /** Next card. A stacked shoe that runs out throws, a real one can't (8 decks are far more than a round needs). */
    public Card draw() {
        Card c = cards.pollFirst();
        if (c == null) throw new IllegalStateException("The shoe is empty");
        return c;
    }

    public int remaining() {
        return cards.size();
    }
}
