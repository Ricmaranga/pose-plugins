package it.bamboo.core.economy.gui;

import it.bamboo.core.BambooCore;
import it.bamboo.core.economy.Currency;
import it.bamboo.core.gui.GuiButton;
import it.bamboo.core.gui.PaginatedGui;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.List;
import java.util.function.Consumer;

/** Lists every registered currency (built-in and from other plugins) and returns the admin's choice. */
public final class CurrencyPickerGui extends PaginatedGui<Plugin, Currency> {

    private final Consumer<String> onPick;
    private final Runnable onBack;

    public CurrencyPickerGui(Plugin owner, Player viewer, Consumer<String> onPick, Runnable onBack) {
        super(owner, viewer, "&8Pick a currency", 4, 0);
        this.onPick = onPick;
        this.onBack = onBack;
    }

    @Override
    protected List<Currency> entries() {
        return BambooCore.get().currencies().all();
    }

    @Override
    protected GuiButton entryButton(Currency c, int slot) {
        return GuiButton.builder()
                .material(c.icon())
                .name("&e" + c.displayName())
                .lore("&7Id: &f" + c.id(),
                        "&7Example: " + c.format(c.isWholeNumber() ? 10 : 1000),
                        c.isAvailable() ? "&aAvailable" : "&cUnavailable right now",
                        "",
                        "&aClick &7to choose")
                .slot(slot)
                .onLeft(e -> {
                    close();
                    onPick.accept(c.id());
                })
                .build();
    }

    @Override
    protected void decorate() {
        setButton(GuiButton.backButton(inventory.getSize() - 9, e -> {
            close();
            if (onBack != null) onBack.run();
        }));
    }
}
