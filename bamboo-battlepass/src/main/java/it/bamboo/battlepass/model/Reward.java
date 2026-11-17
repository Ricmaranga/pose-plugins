package it.bamboo.battlepass.model;

import it.bamboo.core.economy.Price;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * What one level gives in one lane: items, console commands and bbCore currencies, all at once.
 * The optional name and icon are only for display; without them the menu uses the first item.
 * Items are copied on the way in and out, so callers can never change a reward by accident.
 */
public final class Reward {

    public static final int MAX_ITEMS = 27;

    private String name;
    private ItemStack icon;
    private final List<ItemStack> items = new ArrayList<>();
    private final List<String> commands = new ArrayList<>();
    private Price currencies = Price.FREE;

    /** Nothing to hand out (a name or icon alone is not a reward). */
    public boolean isEmpty() {
        return items.isEmpty() && commands.isEmpty() && currencies.isFree();
    }

    /** Nothing at all is set, so the reward can be left out of the file. */
    public boolean isBlank() {
        return isEmpty() && (name == null || name.isEmpty()) && icon == null;
    }

    public String name() {
        return name;
    }

    public void setName(String name) {
        this.name = name == null || name.isBlank() ? null : name;
    }

    public ItemStack icon() {
        return icon == null ? null : icon.clone();
    }

    public void setIcon(ItemStack icon) {
        this.icon = icon == null || icon.getType().isAir() ? null : icon.clone();
    }

    public List<ItemStack> items() {
        List<ItemStack> copy = new ArrayList<>(items.size());
        for (ItemStack i : items) copy.add(i.clone());
        return copy;
    }

    /** @return false when the reward already holds {@link #MAX_ITEMS} items or the item is air. */
    public boolean addItem(ItemStack item) {
        if (item == null || item.getType().isAir() || items.size() >= MAX_ITEMS) return false;
        items.add(item.clone());
        return true;
    }

    public void removeItem(int index) {
        if (index >= 0 && index < items.size()) items.remove(index);
    }

    public List<String> commands() {
        return List.copyOf(commands);
    }

    public void addCommand(String command) {
        if (command == null) return;
        String c = command.trim();
        if (c.startsWith("/")) c = c.substring(1);
        if (!c.isEmpty()) commands.add(c);
    }

    public void removeLastCommand() {
        if (!commands.isEmpty()) commands.remove(commands.size() - 1);
    }

    public void clearCommands() {
        commands.clear();
    }

    public Price currencies() {
        return currencies;
    }

    public void setCurrencies(Price currencies) {
        this.currencies = currencies == null ? Price.FREE : currencies;
    }

    public void clear() {
        name = null;
        icon = null;
        items.clear();
        commands.clear();
        currencies = Price.FREE;
    }
}
