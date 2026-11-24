package it.bamboo.casino.engine.cards;

import java.util.random.RandomGenerator;

/**
 * One player's blackjack shoe between rounds. It carries over, so the cards left go down as they play, and a new
 * shuffled shoe replaces it before a round when:
 * <ul>
 *     <li>there is none yet, or the table's number of decks changed;</li>
 *     <li>the cut card has come out: {@code cutCard} of the shoe has been dealt (or fewer than {@value #MIN_CARDS}
 *     cards are left);</li>
 *     <li>the player bets more than in their previous round, if {@code reshuffleOnRaise}. Card counting only pays when
 *     the counter bets more while the cards left are good, and a higher bet gets them a fresh shoe instead.</li>
 * </ul>
 * Pure logic, no Bukkit.
 */
public final class PlayerShoe {

    /** Why the shoe was shuffled before the current round. */
    public enum Shuffle {NONE, NEW, CUT_CARD, BET_RAISED}

    /** Below this many cards a round could run the shoe dry, so it is reshuffled whatever the cut card says. */
    static final int MIN_CARDS = 20;

    private Shoe shoe;
    private double lastBet = -1;
    private Shuffle lastShuffle = Shuffle.NONE;

    /**
     * Gets the shoe ready for a round with base bet {@code bet} (doubles and splits don't count).
     *
     * @return why it was shuffled, or {@link Shuffle#NONE} if the round goes on with the same shoe
     */
    public Shuffle prepare(int decks, double cutCard, boolean reshuffleOnRaise, double bet, RandomGenerator rng) {
        Shuffle why;
        if (shoe == null || shoe.decks() != Math.max(1, decks)) why = Shuffle.NEW;
        else if (shoe.dealtShare() >= cutCard || shoe.remaining() < MIN_CARDS) why = Shuffle.CUT_CARD;
        else if (reshuffleOnRaise && lastBet >= 0 && bet > lastBet + 1e-9) why = Shuffle.BET_RAISED;
        else why = Shuffle.NONE;
        if (why != Shuffle.NONE) shoe = Shoe.shuffled(decks, rng);
        lastBet = bet;
        lastShuffle = why;
        return why;
    }

    /** The shoe, or null before the first round. */
    public Shoe shoe() {
        return shoe;
    }

    /** Why the shoe was shuffled before the latest round. */
    public Shuffle lastShuffle() {
        return lastShuffle;
    }
}
