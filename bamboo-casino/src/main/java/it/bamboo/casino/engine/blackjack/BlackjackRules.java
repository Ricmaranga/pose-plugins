package it.bamboo.casino.engine.blackjack;

/**
 * Table rules.
 *
 * @param maxHands       hands a player can end up with by splitting (1 = no split, 2 = one split, ...)
 * @param dealerPeeks    the dealer checks for blackjack under an ace or ten, so doubles and splits are never lost to it
 * @param blackjackPays  profit on a natural, as a fraction of the bet (1.5 = 3:2, 1.2 = 6:5)
 */
public record BlackjackRules(int decks, boolean dealerHitsSoft17, double blackjackPays, boolean dealerPeeks,
                             boolean allowDouble, boolean doubleAfterSplit, int maxHands, boolean splitAcesOneCard,
                             boolean allowSurrender) {

    public static final BlackjackRules STANDARD = new BlackjackRules(6, false, 1.5, true, true, true, 2, true, false);

    public BlackjackRules {
        decks = Math.max(1, Math.min(8, decks));
        maxHands = Math.max(1, Math.min(2, maxHands));
        blackjackPays = Math.max(0, blackjackPays);
    }

    public boolean allowSplit() {
        return maxHands > 1;
    }
}
