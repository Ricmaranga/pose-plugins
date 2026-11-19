package it.bamboo.casino.engine.cards;

public enum Rank {
    ACE("A", 1),
    TWO("2", 2),
    THREE("3", 3),
    FOUR("4", 4),
    FIVE("5", 5),
    SIX("6", 6),
    SEVEN("7", 7),
    EIGHT("8", 8),
    NINE("9", 9),
    TEN("10", 10),
    JACK("J", 10),
    QUEEN("Q", 10),
    KING("K", 10);

    private final String label;
    private final int value;

    Rank(String label, int value) {
        this.label = label;
        this.value = value;
    }

    public String label() {
        return label;
    }

    /** Blackjack value with the ace counted as 1 (hands add 10 for a soft ace themselves). */
    public int value() {
        return value;
    }

    /** Baccarat value: tens and faces count 0. */
    public int baccaratValue() {
        return value % 10;
    }

    public boolean isFace() {
        return this == JACK || this == QUEEN || this == KING;
    }
}
