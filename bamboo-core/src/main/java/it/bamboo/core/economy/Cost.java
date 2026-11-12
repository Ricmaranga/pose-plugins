package it.bamboo.core.economy;

import java.util.Locale;
import java.util.Objects;

/** One part of a {@link Price}: an amount in one currency. */
public record Cost(String currency, double amount) {

    public Cost {
        Objects.requireNonNull(currency, "currency");
        currency = currency.trim().toLowerCase(Locale.ROOT);
        if (!Double.isFinite(amount) || amount < 0) amount = 0;
    }

    public Cost times(double factor) {
        return new Cost(currency, amount * Math.max(0, factor));
    }
}
