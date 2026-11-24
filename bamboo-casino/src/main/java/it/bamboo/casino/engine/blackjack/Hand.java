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
        return bestTotal(cards);
    }

    /** Total of the first {@code n} cards only (for showing the dealer's up card while the hole card is hidden). */
    public int totalOf(int n) {
        return bestTotal(cards.subList(0, Math.max(0, Math.min(n, cards.size()))));
    }

    /** True when an ace is being counted as 11. */
    public boolean soft() {
        return isSoft(cards);
    }

    /** Best total of any cards (e.g. the ones lying face up): an ace counts 11 when that doesn't bust them. */
    public static int bestTotal(List<Card> cards) {
        int hard = hardTotal(cards);
        return hasAce(cards) && hard + 10 <= 21 ? hard + 10 : hard;
    }

    /** True when an ace among {@code cards} is being counted as 11. */
    public static boolean isSoft(List<Card> cards) {
        return hasAce(cards) && hardTotal(cards) + 10 <= 21;
    }

    private static int hardTotal(List<Card> cards) {
        int sum = 0;
        for (Card c : cards) sum += c.rank().value();
        return sum;
    }

    private static boolean hasAce(List<Card> cards) {
        for (Card c : cards) if (c.rank() == Rank.ACE) return true;
        return false;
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
