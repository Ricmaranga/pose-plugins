package it.bamboo.core.economy.gui;

import it.bamboo.core.BambooCore;
import it.bamboo.core.economy.Cost;
import it.bamboo.core.economy.Currency;
import it.bamboo.core.economy.Price;
import it.bamboo.core.gui.GuiButton;
import it.bamboo.core.gui.BambooGui;
import it.bamboo.core.util.Numbers;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Generic in-game editor for a {@link Price}: add a cost in any registered currency, change amounts, remove costs.
 * Lives in BambooCore so every Bamboo plugin edits prices the same way.
 * <p>
 * Every change is pushed to {@code onChange} immediately (the caller saves it); {@code onBack} reopens the caller's menu.
 */
public final class PriceEditorGui extends BambooGui<Plugin> {

    private static final int MAX_COSTS = 27;

    private final String title;
    private final Consumer<Price> onChange;
    private final Runnable onBack;
    private Price price;

    public PriceEditorGui(Plugin owner, Player viewer, String title, Price initial, Consumer<Price> onChange, Runnable onBack) {
        super(owner, viewer, title, 4);
        this.title = title;
        this.price = initial == null ? Price.FREE : initial;
        this.onChange = onChange;
        this.onBack = onBack;
    }

    @Override
    protected void build() {
        var registry = BambooCore.get().currencies();
        List<Cost> costs = price.costs();
        for (int i = 0; i < costs.size() && i < MAX_COSTS; i++) {
            Cost cost = costs.get(i);
            Currency c = registry.get(cost.currency());
            List<String> lore = new ArrayList<>();
            lore.add("&7Currency id: &f" + cost.currency());
            lore.add("&7Amount: &f" + (c == null ? Numbers.format(cost.amount()) : c.format(c.normalize(cost.amount()))));
            if (c == null) lore.add("&c⚠ Unknown currency: players can't pay this!");
            else if (!c.isAvailable()) lore.add("&c⚠ Currently unavailable (provider missing)");
            lore.add("");
            lore.add("&aLeft-click &7to change the amount");
            lore.add("&cShift-right-click &7to remove");
            setButton(GuiButton.builder()
                    .material(c == null ? Material.BARRIER : c.icon())
                    .name("&e" + (c == null ? cost.currency() : c.displayName()))
                    .lore(lore)
                    .slot(i)
                    .onLeft(e -> askAmount(cost.currency()))
                    .onShiftRight(e -> update(price.without(cost.currency())))
                    .build());
        }
        if (costs.isEmpty()) {
            setButton(GuiButton.builder().material(Material.LIME_STAINED_GLASS_PANE).name("&aCurrently free")
                    .lore("&7Add a cost below to make this paid.").slot(13).build());
        }

        for (int i = 27; i < 36; i++) setButton(GuiButton.filler(i, Material.GRAY_STAINED_GLASS_PANE));
        setButton(GuiButton.backButton(27, e -> {
            close();
            if (onBack != null) onBack.run();
        }));
        setButton(GuiButton.builder().material(Material.EMERALD).name("&aAdd a cost")
                .lore("&7Pick any currency installed on", "&7this server, then type the amount.").slot(31)
                .onLeft(e -> navigate(() -> new CurrencyPickerGui(plugin, viewer, this::askAmount, this::open)))
                .build());
        setButton(GuiButton.builder().material(Material.LAVA_BUCKET).name("&cMake it free")
                .lore("&7Removes every cost.", "", "&cShift-right-click &7to confirm").slot(35)
                .onShiftRight(e -> update(Price.FREE))
                .build());
    }

    private void askAmount(String currencyId) {
        close();
        var core = BambooCore.get();
        Currency c = core.currencies().get(currencyId);
        String name = c == null ? currencyId : c.displayName();
        core.chatInput().prompt(plugin, viewer,
                core.messages().get("price-editor.enter-amount", "currency", name, "title", title),
                text -> {
                    Double amount = Numbers.parseDouble(text);
                    if (amount == null || amount < 0) {
                        core.messages().send(viewer, "price-editor.invalid-amount", "input", text);
                    } else if (amount == 0) {
                        price = price.without(currencyId);
                        onChange.accept(price);
                    } else {
                        price = price.with(new Cost(currencyId, amount));
                        onChange.accept(price);
                    }
                    open();
                },
                this::open);
    }

    private void update(Price newPrice) {
        price = newPrice;
        onChange.accept(price);
        refresh();
    }
}
