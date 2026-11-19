package it.bamboo.casino.engine.roulette;

/** Roulette bets. Outside bets all lose on 0 and 00. */
public enum BetType {
    STRAIGHT(35),
    RED(1),
    BLACK(1),
    ODD(1),
    EVEN(1),
    LOW(1),
    HIGH(1),
    DOZEN_1(2),
    DOZEN_2(2),
    DOZEN_3(2),
    COLUMN_1(2),
    COLUMN_2(2),
    COLUMN_3(2);

    private final int payout;

    BetType(int payout) {
        this.payout = payout;
    }

    /** Profit per unit staked: 35 for 35:1. */
    public int payout() {
        return payout;
    }

    /**
     * @param number the chosen pocket, for {@link #STRAIGHT} only
     */
    public boolean wins(int pocket, int number) {
        if (this == STRAIGHT) return pocket == number;
        if (Roulette.isZero(pocket)) return false;
        return switch (this) {
            case RED -> Roulette.color(pocket) == Roulette.Color.RED;
            case BLACK -> Roulette.color(pocket) == Roulette.Color.BLACK;
            case ODD -> pocket % 2 == 1;
            case EVEN -> pocket % 2 == 0;
            case LOW -> pocket <= 18;
            case HIGH -> pocket >= 19;
            case DOZEN_1 -> pocket <= 12;
            case DOZEN_2 -> pocket >= 13 && pocket <= 24;
            case DOZEN_3 -> pocket >= 25;
            case COLUMN_1 -> pocket % 3 == 1;
            case COLUMN_2 -> pocket % 3 == 2;
            case COLUMN_3 -> pocket % 3 == 0;
            case STRAIGHT -> false;
        };
    }

    /** Config/gui.yml key, e.g. {@code dozen-1}. */
    public String key() {
        return name().toLowerCase(java.util.Locale.ROOT).replace('_', '-');
    }
}
