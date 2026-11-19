package it.bamboo.casino.engine.cards;

public enum Suit {
    SPADES('♠', false),
    HEARTS('♥', true),
    DIAMONDS('♦', true),
    CLUBS('♣', false);

    private final char symbol;
    private final boolean red;

    Suit(char symbol, boolean red) {
        this.symbol = symbol;
        this.red = red;
    }

    public char symbol() {
        return symbol;
    }

    public boolean red() {
        return red;
    }
}
