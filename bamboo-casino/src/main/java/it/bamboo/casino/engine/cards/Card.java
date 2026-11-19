package it.bamboo.casino.engine.cards;

import java.util.Objects;

public record Card(Rank rank, Suit suit) {

    public Card {
        Objects.requireNonNull(rank, "rank");
        Objects.requireNonNull(suit, "suit");
    }

    /** "A♠", "10♥". */
    public String label() {
        return rank.label() + suit.symbol();
    }

    /** 0..51, stable across versions (resource packs map custom model data to it). */
    public int index() {
        return suit.ordinal() * 13 + rank.ordinal();
    }
}
