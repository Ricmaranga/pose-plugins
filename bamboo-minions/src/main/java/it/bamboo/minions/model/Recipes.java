package it.bamboo.minions.model;

import org.bukkit.Material;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What the auto-smelt and auto-block upgrades make of a harvest: {@code smelt} item → what the furnace makes of it
 * (1 for 1), {@code blocks} item → the block {@code amount} of them make.
 */
public record Recipes(Map<Material, Material> smelt, Map<Material, Compact> blocks) {

    /** {@code amount} of an item make one {@code block}. */
    public record Compact(Material block, int amount) {
    }

    public static final Recipes NONE = new Recipes(Map.of(), Map.of());

    public Recipes {
        smelt = Collections.unmodifiableMap(new LinkedHashMap<>(smelt));
        blocks = Collections.unmodifiableMap(new LinkedHashMap<>(blocks));
    }

    /** Only the recipes of the upgrades that are on. */
    public Recipes only(boolean smelting, boolean packing) {
        if (smelting && packing) return this;
        return new Recipes(smelting ? smelt : Map.of(), packing ? blocks : Map.of());
    }

    /** What auto-smelt does for these drops: {from, to} pairs (empty: nothing to smelt). */
    public List<Material[]> smeltsFor(List<Drop> drops) {
        List<Material[]> out = new ArrayList<>();
        for (Drop d : drops) {
            Material to = smelt.get(d.item());
            if (to != null && out.stream().noneMatch(p -> p[0] == d.item())) out.add(new Material[]{d.item(), to});
        }
        return out;
    }

    /**
     * What auto-block packs for these drops, as they are or after the furnace ({@code smelted}): item → its compact
     * (empty: nothing to pack).
     */
    public Map<Material, Compact> blocksFor(List<Drop> drops, boolean smelted) {
        Map<Material, Compact> out = new LinkedHashMap<>();
        for (Drop d : drops) {
            Material item = smelted ? smelt.getOrDefault(d.item(), d.item()) : d.item();
            Compact c = blocks.get(item);
            if (c != null) out.put(item, c);
        }
        return out;
    }

    /**
     * {@code "HAY_BLOCK"} (9 make one) or {@code "HAY_BLOCK 4"}; null for {@code none}, an unknown block or a bad
     * amount.
     */
    public static Compact parseCompact(String text) {
        if (text == null) return null;
        String[] parts = text.trim().split("\\s+");
        if (parts.length == 0 || parts[0].equalsIgnoreCase("none")) return null;
        Material block = Material.matchMaterial(parts[0]);
        if (!Materials.isItem(block)) return null;
        int amount = 9;
        if (parts.length > 1) {
            try {
                amount = Integer.parseInt(parts[1]);
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return amount >= 2 && amount <= 64 ? new Compact(block, amount) : null;
    }
}
