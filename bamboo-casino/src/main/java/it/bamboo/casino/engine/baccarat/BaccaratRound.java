package it.bamboo.casino.engine.baccarat;

import it.bamboo.casino.engine.cards.Card;
import it.bamboo.casino.engine.cards.Shoe;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * One coup of Punto Banco with the standard drawing rules (the "tableau"). The whole round is decided by the cards:
 * there are no decisions, so it is played in full on creation and the menu only animates it.
 */
public final class BaccaratRound {

    public enum Side {PLAYER, BANKER, TIE}

    /** A card in the order it was dealt. */
    public record Deal(Side to, Card card) {
    }

    private final List<Card> player = new ArrayList<>(3);
    private final List<Card> banker = new ArrayList<>(3);
    private final List<Deal> order = new ArrayList<>(6);

    private BaccaratRound() {
    }

    public static BaccaratRound play(Shoe shoe) {
        BaccaratRound r = new BaccaratRound();
        r.give(Side.PLAYER, shoe);
        r.give(Side.BANKER, shoe);
        r.give(Side.PLAYER, shoe);
        r.give(Side.BANKER, shoe);
        int p = r.playerTotal(), b = r.bankerTotal();
        if (p >= 8 || b >= 8) return r; // natural: nobody draws

        Card playerThird = null;
        if (p <= 5) {
            r.give(Side.PLAYER, shoe);
            playerThird = r.player.get(2);
        }
        if (bankerDraws(b, playerThird == null ? -1 : playerThird.rank().baccaratValue())) r.give(Side.BANKER, shoe);
        return r;
    }

    /**
     * @param third the player's third card value, or -1 when the player stood
     */
    static boolean bankerDraws(int bankerTotal, int third) {
        if (third < 0) return bankerTotal <= 5;
        return switch (bankerTotal) {
            case 0, 1, 2 -> true;
            case 3 -> third != 8;
            case 4 -> third >= 2 && third <= 7;
            case 5 -> third >= 4 && third <= 7;
            case 6 -> third == 6 || third == 7;
            default -> false;
        };
    }

    private void give(Side side, Shoe shoe) {
        Card c = shoe.draw();
        (side == Side.PLAYER ? player : banker).add(c);
        order.add(new Deal(side, c));
    }

    public static int total(List<Card> cards) {
        int sum = 0;
        for (Card c : cards) sum += c.rank().baccaratValue();
        return sum % 10;
    }

    public int playerTotal() {
        return total(player);
    }

    public int bankerTotal() {
        return total(banker);
    }

    public Side winner() {
        int p = playerTotal(), b = bankerTotal();
        return p > b ? Side.PLAYER : b > p ? Side.BANKER : Side.TIE;
    }

    public boolean natural() {
        List<Card> p2 = player.subList(0, 2), b2 = banker.subList(0, 2);
        return total(p2) >= 8 || total(b2) >= 8;
    }

    public List<Card> player() {
        return Collections.unmodifiableList(player);
    }

    public List<Card> banker() {
        return Collections.unmodifiableList(banker);
    }

    public List<Deal> order() {
        return Collections.unmodifiableList(order);
    }

    /**
     * What a bet on {@code side} pays back per unit staked, stake included.
     *
     * @param bankerPays profit on a winning banker bet (0.95 = 5% commission)
     * @param tiePays    profit on a winning tie bet (8 = 8:1)
     * @param tiePushes  a tie gives player and banker bets their stake back
     */
    public double returnFor(Side side, double bankerPays, double tiePays, boolean tiePushes) {
        Side w = winner();
        if (w == Side.TIE && side != Side.TIE) return tiePushes ? 1 : 0;
        if (w != side) return 0;
        return switch (side) {
            case PLAYER -> 2;
            case BANKER -> 1 + bankerPays;
            case TIE -> 1 + tiePays;
        };
    }
}
