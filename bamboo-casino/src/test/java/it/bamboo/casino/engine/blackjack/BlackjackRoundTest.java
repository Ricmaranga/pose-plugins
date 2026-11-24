package it.bamboo.casino.engine.blackjack;

import it.bamboo.casino.engine.cards.Card;
import it.bamboo.casino.engine.cards.Rank;
import it.bamboo.casino.engine.cards.Shoe;
import it.bamboo.casino.engine.cards.Suit;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BlackjackRoundTest {

    /** Deal order: player, dealer up, player, dealer hole, then draws. */
    private static BlackjackRound round(BlackjackRules rules, Rank... ranks) {
        List<Card> cards = new ArrayList<>();
        for (Rank r : ranks) cards.add(new Card(r, Suit.SPADES));
        BlackjackRound round = new BlackjackRound(rules, Shoe.stacked(cards));
        round.deal();
        return round;
    }

    private static BlackjackRound round(Rank... ranks) {
        return round(BlackjackRules.STANDARD, ranks);
    }

    @Test
    void naturalPaysThreeToTwoWithoutPlaying() {
        BlackjackRound r = round(Rank.ACE, Rank.NINE, Rank.KING, Rank.SEVEN);
        assertEquals(BlackjackRound.Phase.DONE, r.phase());
        assertEquals(BlackjackRound.Outcome.BLACKJACK, r.outcome(0));
        assertEquals(2.5, r.returnUnits(0));
        assertEquals(2, r.dealer().cards().size(), "the dealer doesn't draw against a natural");
    }

    @Test
    void dealerPeekEndsTheRoundBeforeAnyDecision() {
        BlackjackRound r = round(Rank.TEN, Rank.ACE, Rank.SIX, Rank.KING);
        assertEquals(BlackjackRound.Phase.DONE, r.phase());
        assertEquals(BlackjackRound.Outcome.LOSE, r.outcome(0));
        BlackjackRound both = round(Rank.ACE, Rank.ACE, Rank.KING, Rank.QUEEN);
        assertEquals(BlackjackRound.Outcome.PUSH, both.outcome(0));
    }

    @Test
    void softAceTotals() {
        BlackjackRound r = round(Rank.ACE, Rank.TEN, Rank.SIX, Rank.SEVEN, Rank.TEN);
        Hand h = r.activeHand();
        assertEquals(17, h.total());
        assertTrue(h.soft());
        r.hit(); // A + 6 + 10 = 17 hard
        assertEquals(17, r.hands().get(0).total());
        assertFalse(r.hands().get(0).soft());
    }

    @Test
    void totalsOfAnyCardsForTheOnesLyingFaceUp() {
        Card ace = new Card(Rank.ACE, Suit.HEARTS), six = new Card(Rank.SIX, Suit.CLUBS), king = new Card(Rank.KING, Suit.SPADES);
        assertEquals(17, Hand.bestTotal(List.of(ace, six)));
        assertTrue(Hand.isSoft(List.of(ace, six)));
        assertEquals(17, Hand.bestTotal(List.of(ace, six, king)));
        assertFalse(Hand.isSoft(List.of(ace, six, king)));
        assertEquals(16, Hand.bestTotal(List.of(six, king)));
        assertEquals(0, Hand.bestTotal(List.of()));
        BlackjackRound r = round(Rank.ACE, Rank.TEN, Rank.SIX, Rank.SEVEN);
        assertEquals(11, r.activeHand().totalOf(1));
        assertEquals(0, r.activeHand().totalOf(0));
    }

    @Test
    void dealerStandsOnSoft17ByDefaultAndHitsItWhenConfigured() {
        BlackjackRound stand = round(Rank.TEN, Rank.ACE, Rank.EIGHT, Rank.SIX, Rank.TEN);
        stand.stand();
        assertEquals(2, stand.dealer().cards().size());
        assertEquals(17, stand.dealer().total());
        assertEquals(BlackjackRound.Outcome.WIN, stand.outcome(0));

        BlackjackRules h17 = new BlackjackRules(6, true, 1.5, true, true, true, 2, true, false);
        BlackjackRound hit = round(h17, Rank.TEN, Rank.ACE, Rank.EIGHT, Rank.SIX, Rank.TEN);
        hit.stand();
        assertEquals(3, hit.dealer().cards().size());
        assertEquals(17, hit.dealer().total());
    }

    @Test
    void doubleTakesOneCardAndPaysTwoUnits() {
        // 6 + 5 = 11 vs dealer 6 (hole 10); double draws 10 -> 21; dealer 16 draws K -> bust
        BlackjackRound r = round(Rank.SIX, Rank.SIX, Rank.FIVE, Rank.TEN, Rank.TEN, Rank.KING);
        assertTrue(r.canDouble());
        r.doubleDown();
        assertEquals(BlackjackRound.Phase.DONE, r.phase());
        assertEquals(2, r.totalStakeUnits());
        assertEquals(BlackjackRound.Outcome.WIN, r.outcome(0));
        assertEquals(4.0, r.returnUnits(0));
    }

    @Test
    void splitPlaysTwoHands() {
        // 8, 8 vs dealer 6 (hole 10); split -> 8+3, 8+2; hit the first -> 21; stand the second; dealer 16 draws 9 -> bust
        BlackjackRound r = round(Rank.EIGHT, Rank.SIX, Rank.EIGHT, Rank.TEN, Rank.THREE, Rank.TWO, Rank.TEN, Rank.NINE);
        assertTrue(r.canSplit());
        r.split();
        assertEquals(2, r.hands().size());
        assertEquals(0, r.activeIndex());
        r.hit();
        assertEquals(21, r.hands().get(0).total());
        assertEquals(1, r.activeIndex(), "21 ends the hand by itself");
        r.stand();
        assertEquals(BlackjackRound.Phase.DONE, r.phase());
        assertEquals(BlackjackRound.Outcome.WIN, r.outcome(0));
        assertEquals(BlackjackRound.Outcome.WIN, r.outcome(1));
        assertEquals(4.0, r.totalReturnUnits());
        assertFalse(r.hands().get(0).blackjack(), "21 after a split is not a blackjack");
    }

    @Test
    void splitAcesGetOneCardEach() {
        BlackjackRound r = round(Rank.ACE, Rank.SIX, Rank.ACE, Rank.TEN, Rank.KING, Rank.FIVE, Rank.SEVEN);
        r.split();
        assertEquals(BlackjackRound.Phase.DONE, r.phase());
        assertEquals(2, r.hands().get(0).cards().size());
        assertEquals(2, r.hands().get(1).cards().size());
    }

    @Test
    void cantSplitTwiceWithTwoHands() {
        BlackjackRound r = round(Rank.EIGHT, Rank.SIX, Rank.EIGHT, Rank.TEN, Rank.EIGHT, Rank.TWO, Rank.TEN);
        r.split();
        assertFalse(r.canSplit());
        assertThrows(IllegalStateException.class, r::split);
    }

    @Test
    void bustLosesAndTheDealerDoesNotDraw() {
        BlackjackRound r = round(Rank.TEN, Rank.SIX, Rank.SIX, Rank.TEN, Rank.KING);
        r.hit();
        assertEquals(BlackjackRound.Phase.DONE, r.phase());
        assertEquals(BlackjackRound.Outcome.BUST, r.outcome(0));
        assertEquals(2, r.dealer().cards().size(), "nothing left to beat: the dealer doesn't draw");
    }

    @Test
    void standAllFinishesTheRound() {
        BlackjackRound r = round(Rank.TEN, Rank.NINE, Rank.SEVEN, Rank.NINE);
        r.standAll();
        assertEquals(BlackjackRound.Phase.DONE, r.phase());
        assertEquals(BlackjackRound.Outcome.LOSE, r.outcome(0));
    }

    @Test
    void surrenderReturnsHalf() {
        BlackjackRules rules = new BlackjackRules(6, false, 1.5, true, true, true, 2, true, true);
        BlackjackRound r = round(rules, Rank.TEN, Rank.TEN, Rank.SIX, Rank.NINE);
        assertTrue(r.canSurrender());
        r.surrender();
        assertEquals(0.5, r.returnUnits(0));
    }

    @Test
    void eventsReplayEveryCardInOrder() {
        BlackjackRound r = round(Rank.TEN, Rank.SIX, Rank.FIVE, Rank.TEN, Rank.TWO, Rank.NINE);
        r.hit();
        r.stand();
        List<BlackjackRound.Event> ev = r.events();
        assertEquals(BlackjackRound.Event.Kind.DEAL, ev.get(0).kind());
        assertEquals(0, ev.get(0).hand());
        assertEquals(BlackjackRound.DEALER, ev.get(1).hand());
        assertEquals(BlackjackRound.Event.Kind.DEAL_HOLE, ev.get(3).kind());
        assertEquals(BlackjackRound.Event.Kind.REVEAL_HOLE, ev.get(5).kind());
        long dealerDraws = ev.stream().filter(e -> e.hand() == BlackjackRound.DEALER && e.kind() == BlackjackRound.Event.Kind.DEAL).count();
        assertEquals(r.dealer().cards().size() - 1, dealerDraws);
    }
}
