package it.bamboo.casino.engine.cards;

import org.junit.jupiter.api.Test;

import java.util.SplittableRandom;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

class PlayerShoeTest {

    private final SplittableRandom rng = new SplittableRandom(3);

    private static void deal(Shoe s, int cards) {
        for (int i = 0; i < cards; i++) s.draw();
    }

    @Test
    void carriesOverBetweenRoundsAtTheSameOrLowerBet() {
        PlayerShoe ps = new PlayerShoe();
        assertEquals(PlayerShoe.Shuffle.NEW, ps.prepare(6, 0.75, true, 100, rng));
        Shoe first = ps.shoe();
        assertEquals(312, first.remaining());
        deal(first, 10);
        assertEquals(PlayerShoe.Shuffle.NONE, ps.prepare(6, 0.75, true, 100, rng));
        assertEquals(PlayerShoe.Shuffle.NONE, ps.prepare(6, 0.75, true, 50, rng));
        assertSame(first, ps.shoe());
        assertEquals(302, ps.shoe().remaining());
    }

    @Test
    void raisingTheBetGivesAFreshShoe() {
        PlayerShoe ps = new PlayerShoe();
        ps.prepare(6, 0.75, true, 100, rng);
        Shoe first = ps.shoe();
        deal(first, 30);
        assertEquals(PlayerShoe.Shuffle.NONE, ps.prepare(6, 0.75, true, 10, rng));
        // Back up from 10 to 100 is a raise too: no escaping a bad shoe at a high bet without a fresh one.
        assertEquals(PlayerShoe.Shuffle.BET_RAISED, ps.prepare(6, 0.75, true, 100, rng));
        assertNotSame(first, ps.shoe());
        assertEquals(312, ps.shoe().remaining());
    }

    @Test
    void raisingKeepsTheShoeWhenTheRuleIsOff() {
        PlayerShoe ps = new PlayerShoe();
        ps.prepare(6, 0.75, false, 100, rng);
        Shoe first = ps.shoe();
        assertEquals(PlayerShoe.Shuffle.NONE, ps.prepare(6, 0.75, false, 5000, rng));
        assertSame(first, ps.shoe());
    }

    @Test
    void cutCardAndDeckChangesReshuffle() {
        PlayerShoe ps = new PlayerShoe();
        ps.prepare(2, 0.5, true, 100, rng);
        deal(ps.shoe(), 51);
        assertEquals(PlayerShoe.Shuffle.NONE, ps.prepare(2, 0.5, true, 100, rng));
        deal(ps.shoe(), 1); // 52 of 104 dealt: the cut card is out
        assertEquals(PlayerShoe.Shuffle.CUT_CARD, ps.prepare(2, 0.5, true, 100, rng));
        assertEquals(104, ps.shoe().remaining());
        assertEquals(PlayerShoe.Shuffle.NEW, ps.prepare(4, 0.5, true, 100, rng));
        assertEquals(208, ps.shoe().remaining());
    }

    @Test
    void neverStartsARoundWithAlmostNoCards() {
        PlayerShoe ps = new PlayerShoe();
        ps.prepare(1, 0.95, true, 100, rng);
        deal(ps.shoe(), 52 - PlayerShoe.MIN_CARDS + 1);
        assertEquals(PlayerShoe.Shuffle.CUT_CARD, ps.prepare(1, 0.95, true, 100, rng));
    }

    @Test
    void aRealShoeNeverRunsDry() {
        Shoe s = Shoe.shuffled(1, rng);
        deal(s, 200); // a stacked shoe would throw after 52
        assertEquals(52 - (200 - 52 * 3), s.remaining());
    }
}
