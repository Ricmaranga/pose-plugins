package it.bamboo.casino.engine.blackjack;

import it.bamboo.casino.engine.cards.Card;
import it.bamboo.casino.engine.cards.Rank;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** One blackjack hand (the dealer's or one of the player's). */
public final class Hand {

    private final List<Card> cards = new ArrayList<>();
    private final boolean fromSplit;
    private int stakeUnits = 1;
    private boolean doubled;
    private boolean stood;
    private boolean surrendered;
    private boolean splitAces;

    Hand(boolean fromSplit) {
        this.fromSplit = fromSplit;
    }

    void add(Card card) {
        cards.add(card);
    }

    Card removeSecond() {
        return cards.remove(1);
    }

    public List<Card> cards() {
        return Collections.unmodifiableList(cards);
    }

    /** Best total: an ace counts 11 when that doesn't bust the hand. */
    public int total() {
        int sum = 0;
        boolean ace = false;
        for (Card c : cards) {
            sum += c.rank().value();
            if (c.rank() == Rank.ACE) ace = true;
        }
        return ace && sum + 10 <= 21 ? sum + 10 : sum;
    }

    /** Total of the first {@code n} cards only (for showing the dealer's up card while the hole card is hidden). */
    public int totalOf(int n) {
        Hand h = new Hand(false);
        for (int i = 0; i < Math.min(n, cards.size()); i++) h.add(cards.get(i));
        return h.total();
    }

    /** True when an ace is being counted as 11. */
    public boolean soft() {
        int hard = 0;
        boolean ace = false;
        for (Card c : cards) {
            hard += c.rank().value();
            if (c.rank() == Rank.ACE) ace = true;
        }
        return ace && hard + 10 <= 21;
    }

    public boolean bust() {
        return total() > 21;
    }

    /** Two-card 21 that did not come from a split. */
    public boolean blackjack() {
        return !fromSplit && cards.size() == 2 && total() == 21;
    }

    /** No more decisions for this hand. */
    public boolean done() {
        return stood || surrendered || bust() || total() == 21;
    }

    public boolean fromSplit() {
        return fromSplit;
    }

    /** 1 for a normal hand, 2 after doubling. */
    public int stakeUnits() {
        return stakeUnits;
    }

    public boolean doubled() {
        return doubled;
    }

    public boolean surrendered() {
        return surrendered;
    }

    public boolean splitAces() {
        return splitAces;
    }

    void markDoubled() {
        doubled = true;
        stakeUnits = 2;
    }

    void stand() {
        stood = true;
    }

    void surrender() {
        surrendered = true;
    }

    void markSplitAces() {
        splitAces = true;
    }
}
