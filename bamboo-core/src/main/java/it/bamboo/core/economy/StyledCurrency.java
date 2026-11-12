package it.bamboo.core.economy;

import org.bukkit.Material;

/** Base class for currencies whose display comes from a {@link CurrencyStyle}. */
public abstract class StyledCurrency implements Currency {

    private final String id;
    protected volatile CurrencyStyle style;

    protected StyledCurrency(String id, CurrencyStyle style) {
        this.id = id;
        this.style = style;
    }

    @Override
    public final String id() {
        return id;
    }

    @Override
    public String format(double amount) {
        return style.apply(amount, isWholeNumber());
    }

    @Override
    public String displayName() {
        return style.displayName();
    }

    @Override
    public Material icon() {
        return style.icon();
    }

    public void setStyle(CurrencyStyle style) {
        this.style = style;
    }
}
