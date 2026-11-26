package it.bamboo.minions.model;

import org.bukkit.Material;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * How a crop grows, by the vanilla rules: the blocks it grows on, the water it needs and the room it takes. A minion
 * plants only where its crop could grow in vanilla, so wheat never grows on dirt, whatever minions.yml lists.
 */
public enum Growth {
    /** Wheat, carrots, potatoes, beetroots: on farmland, wet (water within 4 blocks). */
    CROP,
    /**
     * Melons and pumpkins: a stem on wet farmland grows its fruit on a free spot right next to it, on farmland or dirt
     * ({@link #isFruitSoil}). The minion plants rows of stems with free rows between them for the fruit.
     */
    STEM,
    /** Sugar cane: on dirt or sand with water right next to that block. */
    CANE,
    /** Cactus: on sand, on every other spot, and never right next to a block. */
    CACTUS,
    /** Nether wart: on soul sand. */
    WART,
    /** Sweet berries: on dirt, grass or farmland. */
    BUSH,
    /** Any other crop: on the soil minions.yml lists, and farmland in it must be wet. */
    ANY;

    /** What vanilla counts as dirt for plants (the {@code dirt} block tag). */
    private static final Set<Material> DIRT = EnumSet.of(Material.DIRT, Material.GRASS_BLOCK, Material.PODZOL,
            Material.COARSE_DIRT, Material.MYCELIUM, Material.ROOTED_DIRT, Material.MOSS_BLOCK, Material.MUD,
            Material.MUDDY_MANGROVE_ROOTS);
    private static final Set<Material> SAND = EnumSet.of(Material.SAND, Material.RED_SAND, Material.SUSPICIOUS_SAND);
    private static final Set<Material> FARMLAND = EnumSet.of(Material.FARMLAND);
    private static final Set<Material> CANE_SOIL = union(DIRT, SAND);
    private static final Set<Material> BUSH_SOIL = union(DIRT, FARMLAND);

    public static Growth of(Material crop) {
        if (crop == null) return ANY;
        return switch (crop) {
            case WHEAT, CARROTS, POTATOES, BEETROOTS, TORCHFLOWER_CROP, PITCHER_CROP -> CROP;
            case MELON, PUMPKIN, MELON_STEM, PUMPKIN_STEM, ATTACHED_MELON_STEM, ATTACHED_PUMPKIN_STEM -> STEM;
            case SUGAR_CANE -> CANE;
            case CACTUS -> CACTUS;
            case NETHER_WART -> WART;
            case SWEET_BERRY_BUSH -> BUSH;
            default -> ANY;
        };
    }

    /** The blocks it grows on in vanilla (for {@link #STEM}: where the stems go); null = whatever minions.yml lists. */
    public Set<Material> allowedSoil() {
        return switch (this) {
            case CROP, STEM -> FARMLAND;
            case CANE -> CANE_SOIL;
            case CACTUS -> SAND;
            case WART -> Set.of(Material.SOUL_SAND);
            case BUSH -> BUSH_SOIL;
            case ANY -> null;
        };
    }

    /** Its soil when minions.yml lists none it can grow on. */
    public List<Material> defaultSoil() {
        return switch (this) {
            case CROP, STEM, ANY -> List.of(Material.FARMLAND);
            case CANE -> List.of(Material.SAND, Material.RED_SAND, Material.DIRT, Material.GRASS_BLOCK);
            case CACTUS -> List.of(Material.SAND, Material.RED_SAND);
            case WART -> List.of(Material.SOUL_SAND);
            case BUSH -> List.of(Material.GRASS_BLOCK, Material.DIRT, Material.PODZOL, Material.COARSE_DIRT, Material.FARMLAND);
        };
    }

    /** Whether its farmland must be wet: water within 4 blocks (with {@code field.needs-water}). */
    public boolean wantsWetFarmland() {
        return this == CROP || this == STEM || this == ANY;
    }

    /** Where a melon or pumpkin can grow next to its stem: farmland or dirt (vanilla). */
    public static boolean isFruitSoil(Material soil) {
        return soil == Material.FARMLAND || DIRT.contains(soil);
    }

    /** The block a stem crop grows (MELON for a melon minion, whether minions.yml says MELON or MELON_STEM). */
    public static Material fruit(Material crop) {
        return switch (crop) {
            case MELON_STEM, ATTACHED_MELON_STEM -> Material.MELON;
            case PUMPKIN_STEM, ATTACHED_PUMPKIN_STEM -> Material.PUMPKIN;
            default -> crop;
        };
    }

    /** Its stem as it grows, before it has a fruit. */
    public static Material stem(Material crop) {
        return fruit(crop) == Material.PUMPKIN ? Material.PUMPKIN_STEM : Material.MELON_STEM;
    }

    /** Its stem bent towards its fruit. */
    public static Material attachedStem(Material crop) {
        return fruit(crop) == Material.PUMPKIN ? Material.ATTACHED_PUMPKIN_STEM : Material.ATTACHED_MELON_STEM;
    }

    private static Set<Material> union(Set<Material> a, Set<Material> b) {
        Set<Material> out = EnumSet.copyOf(a);
        out.addAll(b);
        return out;
    }
}
