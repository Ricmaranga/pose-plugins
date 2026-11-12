package it.bamboo.core.gui;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.List;

/**
 * A GUI that lists entries across pages. The last row is the control bar
 * (previous / page info / next, plus whatever {@link #decorate()} adds).
 * <p>
 * Page changes rebuild in place, without reopening the inventory.
 *
 * @param <P> owning plugin
 * @param <T> entry type
 */
public abstract class PaginatedGui<P extends Plugin, T> extends BambooGui<P> {

    protected int page;

    protected PaginatedGui(P plugin, Player viewer, String title, int rows, int page) {
        super(plugin, viewer, title, Math.max(2, rows));
        this.page = Math.max(0, page);
    }

    /** Entries to list, in display order. Called on every build. */
    protected abstract List<T> entries();

    /** Button for one entry placed at {@code slot}. */
    protected abstract GuiButton entryButton(T entry, int slot);

    /** Slots used for entries. Default: every slot except the last row. */
    protected int[] contentSlots() {
        int n = inventory.getSize() - 9;
        int[] slots = new int[n];
        for (int i = 0; i < n; i++) slots[i] = i;
        return slots;
    }

    /** Adds extra buttons (back, add, ...), called after entries and controls are placed. */
    protected void decorate() {
    }

    /** Shown when there are no entries; null for nothing. */
    protected GuiButton emptyButton(int slot) {
        return GuiButton.builder().material(Material.BARRIER).name("&7Nothing here yet").slot(slot).build();
    }

    protected Material barMaterial() {
        return Material.GRAY_STAINED_GLASS_PANE;
    }

    protected int previousSlot() {
        return inventory.getSize() - 6;
    }

    protected int pageInfoSlot() {
        return inventory.getSize() - 5;
    }

    protected int nextSlot() {
        return inventory.getSize() - 4;
    }

    @Override
    protected final void build() {
        List<T> list = entries();
        int[] slots = contentSlots();
        int perPage = Math.max(1, slots.length);
        int pages = Math.max(1, (list.size() + perPage - 1) / perPage);
        if (page >= pages) page = pages - 1;

        int start = page * perPage;
        for (int i = 0; i < perPage && start + i < list.size(); i++) {
            GuiButton b = entryButton(list.get(start + i), slots[i]);
            if (b != null) setButton(b.getSlot() == slots[i] ? b : b.atSlot(slots[i]));
        }
        if (list.isEmpty()) {
            GuiButton empty = emptyButton(slots.length > 4 ? slots[4] : slots[0]);
            if (empty != null) setButton(empty);
        }

        int barStart = inventory.getSize() - 9;
        for (int i = barStart; i < inventory.getSize(); i++) {
            setButton(GuiButton.filler(i, barMaterial()));
        }
        if (page > 0) {
            setButton(GuiButton.pageButton(previousSlot(), false, e -> setPage(page - 1)));
        }
        if (page < pages - 1) {
            setButton(GuiButton.pageButton(nextSlot(), true, e -> setPage(page + 1)));
        }
        setButton(GuiButton.builder().material(Material.PAPER)
                .name("&fPage &e" + (page + 1) + "&7/&e" + pages)
                .lore("&7" + list.size() + " entries")
                .slot(pageInfoSlot()).build());
        decorate();
    }

    protected void setPage(int newPage) {
        this.page = Math.max(0, newPage);
        refresh();
    }

    public int getPage() {
        return page;
    }
}
