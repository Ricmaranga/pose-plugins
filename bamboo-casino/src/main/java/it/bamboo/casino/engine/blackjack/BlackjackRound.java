package it.bamboo.casino.engine.blackjack;

import it.bamboo.casino.engine.cards.Card;
import it.bamboo.casino.engine.cards.Shoe;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * One round of blackjack against the dealer. Pure game logic, no Bukkit.
 * <p>
 * Every card movement is appended to {@link #events()} in the order it happens, so the menu can replay the round
 * as an animation (and skip straight to the end when the player closes it).
 */
public final class BlackjackRound {

    public enum Phase {NOT_DEALT, PLAYER, DONE}

    public enum Outcome {BLACKJACK, WIN, PUSH, LOSE, BUST, SURRENDER}

    /** {@code hand} is the player hand index, or {@link #DEALER}. */
    public record Event(Kind kind, int hand) {
        public enum Kind {DEAL, DEAL_HOLE, REVEAL_HOLE, SPLIT}
    }

    public static final int DEALER = -1;

    private final BlackjackRules rules;
    private final Shoe shoe;
    private final Hand dealer = new Hand(false);
    private final List<Hand> hands = new ArrayList<>();
    private final List<Event> events = new ArrayList<>();
    private Phase phase = Phase.NOT_DEALT;
    private int active;
    private boolean holeRevealed;

    public BlackjackRound(BlackjackRules rules, Shoe shoe) {
        this.rules = rules;
        this.shoe = shoe;
    }

    /** Deals two cards each. The round may end right away (a natural, or the dealer's peeked blackjack). */
    public void deal() {
        if (phase != Phase.NOT_DEALT) throw new IllegalStateException("Already dealt");
        Hand first = new Hand(false);
        hands.add(first);
        give(first, 0);
        give(dealer, DEALER);
        give(first, 0);
        dealer.add(shoe.draw());
        events.add(new Event(Event.Kind.DEAL_HOLE, DEALER));
        phase = Phase.PLAYER;

        boolean dealerShowsTen = dealer.cards().get(0).rank().value() == 10;
        boolean dealerShowsAce = dealer.cards().get(0).rank().value() == 1;
        if (rules.dealerPeeks() && (dealerShowsTen || dealerShowsAce) && dealer.blackjack()) {
            finish(false);
            return;
        }
        if (first.blackjack()) {
            finish(false);
            return;
        }
        if (first.done()) advance();
    }

    // ------------------------------------------------------------------ player decisions

    public boolean canHit() {
        return phase == Phase.PLAYER && !activeHand().done() && !activeHand().splitAces();
    }

    public boolean canStand() {
        return phase == Phase.PLAYER;
    }

    public boolean canDouble() {
        if (phase != Phase.PLAYER || !rules.allowDouble()) return false;
        Hand h = activeHand();
        return h.cards().size() == 2 && !h.done() && !h.splitAces() && (!h.fromSplit() || rules.doubleAfterSplit());
    }

    public boolean canSplit() {
        if (phase != Phase.PLAYER || !rules.allowSplit() || hands.size() >= rules.maxHands()) return false;
        Hand h = activeHand();
        return h.cards().size() == 2 && h.cards().get(0).rank().value() == h.cards().get(1).rank().value();
    }

    public boolean canSurrender() {
        return phase == Phase.PLAYER && rules.allowSurrender() && hands.size() == 1 && activeHand().cards().size() == 2;
    }

    public void hit() {
        require(canHit());
        Hand h = activeHand();
        give(h, active);
        if (h.done()) advance();
    }

    public void stand() {
        require(canStand());
        activeHand().stand();
        advance();
    }

    /** Doubles the active hand's stake (the caller has already taken the extra bet), draws one card and stands. */
    public void doubleDown() {
        require(canDouble());
        Hand h = activeHand();
        h.markDoubled();
        give(h, active);
        h.stand();
        advance();
    }

    /** Splits the active pair into two hands (the caller has already taken the second bet) and deals to both. */
    public void split() {
        require(canSplit());
        Hand h = activeHand();
        boolean aces = h.cards().get(0).rank().value() == 1;
        Hand second = new Hand(true);
        second.add(h.removeSecond());
        Hand first = new Hand(true);
        first.add(h.cards().get(0));
        hands.set(active, first);
        hands.add(active + 1, second);
        events.add(new Event(Event.Kind.SPLIT, active + 1));
        give(first, active);
        give(second, active + 1);
        if (aces && rules.splitAcesOneCard()) {
            first.markSplitAces();
            second.markSplitAces();
            first.stand();
            second.stand();
        }
        if (first.done()) advance();
    }

    /** Gives up the hand for half the bet back. */
    public void surrender() {
        require(canSurrender());
        activeHand().surrender();
        advance();
    }

    /** Stands on every remaining hand (decision timeout, menu closed, shutdown). */
    public void standAll() {
        while (phase == Phase.PLAYER) {
            activeHand().stand();
            advance();
        }
    }

    // ------------------------------------------------------------------ flow

    private void advance() {
        for (int i = active; i < hands.size(); i++) {
            if (!hands.get(i).done()) {
                active = i;
                return;
            }
        }
        finish(true);
    }

    private void finish(boolean dealerPlays) {
        holeRevealed = true;
        events.add(new Event(Event.Kind.REVEAL_HOLE, DEALER));
        if (dealerPlays && anyHandStillCompetes()) {
            while (dealerShouldHit()) give(dealer, DEALER);
        }
        phase = Phase.DONE;
    }

    private boolean anyHandStillCompetes() {
        for (Hand h : hands) if (!h.bust() && !h.surrendered() && !h.blackjack()) return true;
        return false;
    }

    private boolean dealerShouldHit() {
        int t = dealer.total();
        return t < 17 || (t == 17 && dealer.soft() && rules.dealerHitsSoft17());
    }

    private void give(Hand hand, int index) {
        hand.add(shoe.draw());
        events.add(new Event(Event.Kind.DEAL, index));
    }

    private static void require(boolean allowed) {
        if (!allowed) throw new IllegalStateException("Action not allowed now");
    }

    // ------------------------------------------------------------------ results

    public Outcome outcome(int handIndex) {
        if (phase != Phase.DONE) throw new IllegalStateException("Round not finished");
        Hand h = hands.get(handIndex);
        if (h.surrendered()) return Outcome.SURRENDER;
        if (h.bust()) return Outcome.BUST;
        if (dealer.blackjack()) return h.blackjack() ? Outcome.PUSH : Outcome.LOSE;
        if (h.blackjack()) return Outcome.BLACKJACK;
        if (dealer.bust()) return Outcome.WIN;
        int p = h.total(), d = dealer.total();
        return p > d ? Outcome.WIN : p == d ? Outcome.PUSH : Outcome.LOSE;
    }

    /** What the hand pays back, in units of the base bet (stake included): win 2, push 1, blackjack 2.5, ... */
    public double returnUnits(int handIndex) {
        Hand h = hands.get(handIndex);
        return switch (outcome(handIndex)) {
            case BLACKJACK -> h.stakeUnits() * (1 + rules.blackjackPays());
            case WIN -> h.stakeUnits() * 2.0;
            case PUSH -> h.stakeUnits();
            case SURRENDER -> h.stakeUnits() * 0.5;
            case LOSE, BUST -> 0;
        };
    }

    public double totalReturnUnits() {
        double sum = 0;
        for (int i = 0; i < hands.size(); i++) sum += returnUnits(i);
        return sum;
    }

    /** Base bets in play: one per hand, two for a doubled hand. */
    public int totalStakeUnits() {
        int sum = 0;
        for (Hand h : hands) sum += h.stakeUnits();
        return sum;
    }

    // ------------------------------------------------------------------ accessors

    public Phase phase() {
        return phase;
    }

    public Hand dealer() {
        return dealer;
    }

    public List<Hand> hands() {
        return Collections.unmodifiableList(hands);
    }

    public int activeIndex() {
        return active;
    }

    public Hand activeHand() {
        return hands.get(active);
    }

    public boolean holeRevealed() {
        return holeRevealed;
    }

    public List<Event> events() {
        return Collections.unmodifiableList(events);
    }

    public BlackjackRules rules() {
        return rules;
    }

    /** Dealt cards, for tests and logs. */
    public List<Card> dealerCards() {
        return dealer.cards();
    }
}
