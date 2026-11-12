package it.bamboo.spawners.model;

import it.bamboo.core.gui.ItemTemplate;

import java.util.ArrayList;
import java.util.List;

/** A shop category (its icon in the main shop menu and the entries listed inside). */
public final class ShopCategory {

    private final String id;
    private final String title;
    private final ItemTemplate icon;
    private final List<ShopEntry> entries = new ArrayList<>();

    public ShopCategory(String id, String title, ItemTemplate icon) {
        this.id = id;
        this.title = title;
        this.icon = icon;
    }

    public String id() {
        return id;
    }

    public String title() {
        return title;
    }

    public ItemTemplate icon() {
        return icon;
    }

    public List<ShopEntry> entries() {
        return entries;
    }

    public ShopEntry entry(String entryId) {
        for (ShopEntry e : entries) if (e.id().equalsIgnoreCase(entryId)) return e;
        return null;
    }

    public void replace(ShopEntry updated) {
        for (int i = 0; i < entries.size(); i++) {
            if (entries.get(i).id().equalsIgnoreCase(updated.id())) {
                entries.set(i, updated);
                return;
            }
        }
        entries.add(updated);
    }

    public boolean remove(String entryId) {
        return entries.removeIf(e -> e.id().equalsIgnoreCase(entryId));
    }
}
