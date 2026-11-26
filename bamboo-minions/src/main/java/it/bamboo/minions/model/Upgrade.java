package it.bamboo.minions.model;

import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;

/** What a player can buy once for one minion. Each can then be switched on and off for free. */
public enum Upgrade {
    /** Sells the storage by itself every time it fills up. */
    AUTO_SELL,
    /** What it harvests comes out of a furnace (potatoes → baked potatoes). */
    AUTO_SMELT,
    /** Packs 9 of an item into its block (wheat → hay bale), so the storage lasts much longer. */
    AUTO_BLOCK,
    /**
     * The item filter (which of its drops it keeps), when {@code filter.price} isn't free: bought once, never switched
     * off. Not on the upgrades page: the filter has its own button.
     */
    ITEM_FILTER;

    /** "auto-sell": in files, messages and gui.yml. */
    public String id() {
        return name().toLowerCase(Locale.ROOT).replace('_', '-');
    }

    public static Upgrade byId(String id) {
        if (id == null) return null;
        for (Upgrade u : values()) if (u.id().equalsIgnoreCase(id.trim())) return u;
        return null;
    }

    /** "auto-sell:on,auto-smelt:off": the bought upgrades and whether each is on. */
    public static String encode(Set<Upgrade> bought, Set<Upgrade> on) {
        StringBuilder sb = new StringBuilder();
        for (Upgrade u : values()) {
            if (!bought.contains(u)) continue;
            if (!sb.isEmpty()) sb.append(',');
            sb.append(u.id()).append(on.contains(u) ? ":on" : ":off");
        }
        return sb.toString();
    }

    /** Reads {@link #encode}'s text into {@code bought} and {@code on}; unknown upgrades are skipped. */
    public static void decode(String text, Set<Upgrade> bought, Set<Upgrade> on) {
        if (text == null || text.isBlank()) return;
        for (String part : text.split(",")) {
            String[] kv = part.split(":", 2);
            Upgrade u = byId(kv[0]);
            if (u == null) continue;
            bought.add(u);
            if (kv.length < 2 || !kv[1].trim().equalsIgnoreCase("off")) on.add(u);
        }
    }

    /** A comma list of upgrade ids ("auto-sell,auto-block"), as on a minion item. */
    public static Set<Upgrade> parseList(String text) {
        Set<Upgrade> out = EnumSet.noneOf(Upgrade.class);
        if (text == null) return out;
        for (String part : text.split(",")) {
            Upgrade u = byId(part);
            if (u != null) out.add(u);
        }
        return out;
    }
}
