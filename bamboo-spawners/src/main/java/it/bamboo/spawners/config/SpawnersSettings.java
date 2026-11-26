package it.bamboo.spawners.config;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.EntityType;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.logging.Logger;

/**
 * Typed, validated view of {@code config.yml}. Rebuilt on every reload; invalid values produce a console
 * warning and fall back to a safe default instead of breaking the plugin.
 */
public final class SpawnersSettings {

    public enum ExplosionMode {PROTECT, DROP, DESTROY}

    /** What happens to stored items / XP when a spawner is broken. BLOCK = refuse to break while something is stored. */
    public enum BreakContents {BLOCK, DROP, GIVE, DELETE}

    // entities
    public final Set<EntityType> allowedEntities;
    public final Set<EntityType> blockedEntities;
    // item
    public final String itemName;
    public final List<String> itemLore;
    public final boolean acceptVanillaItems;
    // mining
    public final boolean miningEnabled;
    public final boolean requireSilkTouch;
    public final Set<Material> allowedTools;
    public final double dropChance;
    public final boolean ownerOnlyBreak;
    public final boolean dropToInventory;
    public final boolean sneakBreaksStack;
    public final boolean preventVanillaXp;
    public final boolean creativeDrops;
    public final boolean protectWithoutTool;
    // natural spawners
    public final boolean adoptNatural;
    public final boolean naturalMineable;
    public final boolean naturalRequireSilk;
    public final double naturalDropChance;
    public final boolean claimOnPurchase;
    // access
    public final boolean ownerOnlyMenu;
    // stacking
    public final boolean stackingEnabled;
    public final int maxStack;
    public final boolean requireSameLevel;
    public final boolean sneakToPlace;
    public final boolean addWholeHand;
    public final int maxSpawnCount;
    public final boolean scaleNearbyWithStack;
    public final int maxNearbyCap;
    // limits
    public final boolean limitsEnabled;
    public final int defaultLimit;
    public final boolean countStacked;
    // spawn eggs
    public final boolean allowEggChange;
    // explosions
    public final ExplosionMode explosionMode;
    public final double explosionDropChance;
    public final boolean protectNatural;
    // holograms
    public final boolean hologramsEnabled;
    public final double hologramHeight;
    public final List<String> hologramLines;
    public final List<String> hologramVirtualLines;
    public final List<String> hologramValueLines;
    /** Added for everyone but the owner: whose spawner it is. */
    public final List<String> hologramOthersLines;
    /** ALWAYS = every loaded spawner has a hologram everyone sees; LOOK = only while a player looks at it. */
    public enum HologramMode {ALWAYS, LOOK}
    public final HologramMode hologramMode;
    public final double hologramLookRange;
    public final int hologramLingerTicks;
    // virtual storage
    public final int tickInterval;
    public final boolean requirePlayerNearby;
    public final boolean stopWhenFull;
    public final int maxMsPerPass;
    public final BreakContents storageOnBreak;
    public final BreakContents xpOnBreak;
    public final boolean capacityScalesWithStack;
    // chest link
    public final int chestLinkRadius;
    public final int linkTimeoutSeconds;
    public final Set<Material> linkContainers;
    // spawned mobs
    public final boolean spawnedNoAi;
    // storage
    public final int autosaveSeconds;
    public final boolean autoReload;
    // shop
    public final List<Integer> quantitySteps;
    public final int maxPurchase;

    private SpawnersSettings(FileConfiguration c, Logger log) {
        allowedEntities = entities(c.getStringList("entities.allowed"), log, "entities.allowed");
        blockedEntities = entities(c.getStringList("entities.blocked"), log, "entities.blocked");

        itemName = c.getString("item.name", "&e{type} Spawner &7[Lv. {level}]");
        itemLore = c.getStringList("item.lore");
        acceptVanillaItems = c.getBoolean("item.accept-vanilla-items", true);

        miningEnabled = c.getBoolean("mining.enabled", true);
        requireSilkTouch = c.getBoolean("mining.require-silk-touch", true);
        allowedTools = materials(c.getStringList("mining.allowed-tools"), log, "mining.allowed-tools");
        dropChance = pct(c.getDouble("mining.drop-chance", 100));
        ownerOnlyBreak = c.getBoolean("mining.owner-only", true);
        dropToInventory = c.getBoolean("mining.drop-to-inventory", true);
        sneakBreaksStack = c.getBoolean("mining.sneak-breaks-whole-stack", true);
        preventVanillaXp = c.getBoolean("mining.prevent-vanilla-xp", true);
        creativeDrops = c.getBoolean("mining.creative-drops", false);
        protectWithoutTool = c.getBoolean("mining.protect-without-valid-tool", true);

        adoptNatural = c.getBoolean("natural-spawners.adopt", true);
        naturalMineable = c.getBoolean("natural-spawners.mineable", true);
        naturalRequireSilk = c.getBoolean("natural-spawners.require-silk-touch", true);
        naturalDropChance = pct(c.getDouble("natural-spawners.drop-chance", 100));
        claimOnPurchase = c.getBoolean("natural-spawners.claim-on-purchase", true);

        ownerOnlyMenu = c.getBoolean("access.owner-only-menu", true);

        stackingEnabled = c.getBoolean("stacking.enabled", true);
        maxStack = Math.max(1, c.getInt("stacking.max-stack", 64));
        requireSameLevel = c.getBoolean("stacking.require-same-level", true);
        sneakToPlace = c.getBoolean("stacking.sneak-to-place", true);
        addWholeHand = c.getBoolean("stacking.add-whole-hand", false);
        maxSpawnCount = Math.max(1, c.getInt("stacking.max-spawn-count", 24));
        scaleNearbyWithStack = c.getBoolean("stacking.scale-max-nearby", true);
        maxNearbyCap = Math.max(1, c.getInt("stacking.max-nearby-cap", 48));

        limitsEnabled = c.getBoolean("limits.enabled", true);
        defaultLimit = Math.max(0, c.getInt("limits.default", 50));
        countStacked = c.getBoolean("limits.count-stacked", true);

        allowEggChange = c.getBoolean("spawn-eggs.allow-type-change", false);

        explosionMode = parseEnum(ExplosionMode.class, c.getString("explosions.mode"), ExplosionMode.PROTECT, log, "explosions.mode");
        explosionDropChance = pct(c.getDouble("explosions.drop-chance", 50));
        protectNatural = c.getBoolean("explosions.protect-natural", false);

        hologramsEnabled = c.getBoolean("holograms.enabled", true);
        hologramHeight = c.getDouble("holograms.height", 1.6);
        hologramLines = c.getStringList("holograms.lines");
        hologramVirtualLines = c.getStringList("holograms.virtual-lines");
        hologramValueLines = c.getStringList("holograms.value-lines");
        hologramOthersLines = c.getStringList("holograms.others-lines");
        HologramMode mode;
        try {
            mode = HologramMode.valueOf(c.getString("holograms.mode", "LOOK").trim().toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException e) {
            log.warning("config.yml: holograms.mode must be ALWAYS or LOOK; using LOOK.");
            mode = HologramMode.LOOK;
        }
        hologramMode = mode;
        hologramLookRange = Math.max(1, Math.min(32, c.getDouble("holograms.look-range", 8)));
        hologramLingerTicks = (int) Math.round(Math.max(0, Math.min(60, c.getDouble("holograms.look-linger-seconds", 2))) * 20);

        tickInterval = Math.max(1, c.getInt("virtual-storage.tick-interval", 20));
        requirePlayerNearby = c.getBoolean("virtual-storage.require-player-nearby", true);
        stopWhenFull = c.getBoolean("virtual-storage.stop-when-full", true);
        maxMsPerPass = Math.max(1, c.getInt("virtual-storage.max-ms-per-pass", 5));
        storageOnBreak = parseEnum(BreakContents.class, c.getString("virtual-storage.items-on-break"), BreakContents.BLOCK, log, "virtual-storage.items-on-break");
        xpOnBreak = parseEnum(BreakContents.class, c.getString("virtual-storage.xp-on-break"), BreakContents.GIVE, log, "virtual-storage.xp-on-break");

        capacityScalesWithStack = c.getBoolean("virtual-storage.capacity-scales-with-stack", true);

        chestLinkRadius = Math.max(1, c.getInt("chest-link.radius", 8));
        linkTimeoutSeconds = Math.max(5, c.getInt("chest-link.link-timeout-seconds", 30));
        Set<Material> containers = materials(c.getStringList("chest-link.containers"), log, "chest-link.containers");
        linkContainers = containers.isEmpty() ? EnumSet.of(Material.CHEST, Material.TRAPPED_CHEST, Material.BARREL) : containers;

        spawnedNoAi = c.getBoolean("spawned-mobs.no-ai", false);

        autosaveSeconds = Math.max(5, c.getInt("storage.autosave-seconds", 30));
        autoReload = c.getBoolean("auto-reload", true);

        List<Integer> steps = new ArrayList<>();
        for (Integer i : c.getIntegerList("shop.quantity-steps")) if (i != null && i > 0) steps.add(i);
        quantitySteps = steps.isEmpty() ? List.of(1, 8, 64) : List.copyOf(steps.subList(0, Math.min(3, steps.size())));
        maxPurchase = Math.max(1, c.getInt("shop.max-quantity", 64));
    }

    public static SpawnersSettings load(FileConfiguration config, Logger log) {
        return new SpawnersSettings(config, log);
    }

    /** True if spawners of this type may exist (shop, placement, give). */
    public boolean isAllowed(EntityType type) {
        if (type == null || !type.isSpawnable() || !type.isAlive()) return false;
        if (blockedEntities.contains(type)) return false;
        return allowedEntities.isEmpty() || allowedEntities.contains(type);
    }

    public boolean isAllowedTool(Material tool) {
        return allowedTools.isEmpty() || allowedTools.contains(tool);
    }

    // ------------------------------------------------------------------ parsing helpers

    private static double pct(double v) {
        return Math.max(0, Math.min(100, v));
    }

    private static Set<EntityType> entities(List<String> names, Logger log, String path) {
        Set<EntityType> out = EnumSet.noneOf(EntityType.class);
        for (String n : names) {
            try {
                out.add(EntityType.valueOf(n.trim().toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException e) {
                log.warning("config.yml " + path + ": unknown entity '" + n + "' ignored.");
            }
        }
        return out;
    }

    private static Set<Material> materials(List<String> names, Logger log, String path) {
        Set<Material> out = EnumSet.noneOf(Material.class);
        for (String n : names) {
            Material m = Material.matchMaterial(n.trim());
            if (m == null) log.warning("config.yml " + path + ": unknown material '" + n + "' ignored.");
            else out.add(m);
        }
        return out;
    }

    private static <E extends Enum<E>> E parseEnum(Class<E> type, String text, E def, Logger log, String path) {
        if (text == null) return def;
        try {
            return Enum.valueOf(type, text.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            log.warning("config.yml " + path + ": '" + text + "' is not valid; using " + def + ".");
            return def;
        }
    }

    /** Section helper used by the settings editor. */
    public static boolean isSection(FileConfiguration c, String path) {
        ConfigurationSection s = c.getConfigurationSection(path);
        return s != null;
    }
}
