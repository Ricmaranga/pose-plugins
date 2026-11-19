package it.bamboo.casino.engine.baccarat;

import it.bamboo.casino.engine.baccarat.BaccaratRound.Side;
import it.bamboo.casino.engine.cards.Card;
import it.bamboo.casino.engine.cards.Rank;
import it.bamboo.casino.engine.cards.Shoe;
import it.bamboo.casino.engine.cards.Suit;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BaccaratRoundTest {

    private static Shoe shoe(Rank... ranks) {
        List<Card> cards = new ArrayList<>();
        for (Rank r : ranks) cards.add(new Card(r, Suit.HEARTS));
        return Shoe.stacked(cards);
    }

    @Test
    void naturalStopsTheDeal() {
        BaccaratRound r = BaccaratRound.play(shoe(Rank.FOUR, Rank.TEN, Rank.FIVE, Rank.TWO));
        assertTrue(r.natural());
        assertEquals(9, r.playerTotal());
        assertEquals(2, r.bankerTotal());
        assertEquals(4, r.order().size());
        assertEquals(Side.PLAYER, r.winner());
    }

    @Test
    void playerDrawsOnFiveAndBankerFollowsTheTableau() {
        // P 2+3 = 5 draws a 7 (total 2); B K+4 = 4 draws against a 7 and gets 5 -> 9
        BaccaratRound r = BaccaratRound.play(shoe(Rank.TWO, Rank.KING, Rank.THREE, Rank.FOUR, Rank.SEVEN, Rank.FIVE));
        assertEquals(3, r.player().size());
        assertEquals(3, r.banker().size());
        assertEquals(2, r.playerTotal());
        assertEquals(9, r.bankerTotal());
        assertEquals(Side.BANKER, r.winner());
        assertEquals(Side.PLAYER, r.order().get(4).to());
    }

    @Test
    void tableau() {
        assertTrue(BaccaratRound.bankerDraws(5, -1));
        assertFalse(BaccaratRound.bankerDraws(6, -1));
        assertTrue(BaccaratRound.bankerDraws(2, 8));
        assertFalse(BaccaratRound.bankerDraws(3, 8));
        assertTrue(BaccaratRound.bankerDraws(3, 9));
        assertFalse(BaccaratRound.bankerDraws(4, 1));
        assertTrue(BaccaratRound.bankerDraws(4, 2));
        assertTrue(BaccaratRound.bankerDraws(5, 4));
        assertFalse(BaccaratRound.bankerDraws(5, 3));
        assertTrue(BaccaratRound.bankerDraws(6, 6));
        assertFalse(BaccaratRound.bankerDraws(6, 5));
        assertFalse(BaccaratRound.bankerDraws(7, 6));
    }

    @Test
    void tiePushesSideBetsAndPaysTheTieBet() {
        BaccaratRound tie = BaccaratRound.play(shoe(Rank.FOUR, Rank.FIVE, Rank.FOUR, Rank.THREE));
        assertEquals(Side.TIE, tie.winner());
        assertEquals(1, tie.returnFor(Side.PLAYER, 0.95, 8, true));
        assertEquals(0, tie.returnFor(Side.BANKER, 0.95, 8, false));
        assertEquals(9, tie.returnFor(Side.TIE, 0.95, 8, true));
    }

    @Test
    void houseEdgeIsAboutOnePercentOnBanker() {
        SplittableRandom rng = new SplittableRandom(7);
        double banker = 0, player = 0;
        int n = 200_000;
        for (int i = 0; i < n; i++) {
            BaccaratRound r = BaccaratRound.play(Shoe.shuffled(8, rng));
            banker += r.returnFor(Side.BANKER, 0.95, 8, true);
            player += r.returnFor(Side.PLAYER, 0.95, 8, true);
        }
        assertEquals(0.9894, banker / n, 0.006);
        assertEquals(0.9876, player / n, 0.006);
    }
}
