package it.bamboo.minions;

import it.bamboo.core.economy.Price;
import it.bamboo.core.util.SoundEffect;
import it.bamboo.minions.model.Materials;
import it.bamboo.minions.model.Recipes;
import it.bamboo.minions.model.Upgrade;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.Collections;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.logging.Logger;

/** bbMinions' {@code config.yml}, read once per (re)load. */
public record MinionsSettings(
        boolean autoReload,
        int defaultLimit,
        Set<String> disabledWorlds,
        int radius,
        boolean showCrops,
        float viewRange,
        int regrowTicks,
        boolean protectFarmland,
        boolean needsWater,
        boolean harvestParticles,
        float harvestVolume,
        boolean awayEnabled,
        long maxAwayMs,
        boolean sellEnabled,
        String sellCurrency,
        PriceSource priceSource,
        Map<Material, Double> prices,
        Price autoSellPrice,
        double autoSellRate,
        int payoutMinutes,
        Price autoSmeltPrice,
        Price autoBlockPrice,
        Recipes recipes,
        Price filterPrice,
        Map<Material, Fertilizer> fertilizers,
        int maxFertilizerMinutes,
        int autosaveSeconds,
        boolean hologram,
        double hologramHeight,
        Sounds sounds) {

    /** {@code sell.source}: where sell prices come from (the same choice as bbSpawners' prices.yml). */
    public enum PriceSource {
        /** EssentialsX's worth.yml when it lists the item, otherwise {@code sell.prices}. */
        BOTH,
        /** Only EssentialsX's worth.yml. */
        ESSENTIALS,
        /** Only {@code sell.prices}. */
        BBMINIONS
    }

    /** One fertilizer item: {@code speed}% faster for {@code minutes}. */
    public record Fertilizer(Material item, int speed, int minutes) {
    }

    public record Sounds(SoundEffect place, SoundEffect pickup, SoundEffect upgrade, SoundEffect sell,
                         SoundEffect fertilize, SoundEffect click, SoundEffect error) {
    }

    public static MinionsSettings load(FileConfiguration c, Logger log) {
        Set<String> worlds = new HashSet<>();
        for (String w : c.getStringList("disabled-worlds")) worlds.add(w.toLowerCase(Locale.ROOT));

        Recipes recipes = recipes(c, log);
        Map<Material, Double> prices = new EnumMap<>(Material.class);
        ConfigurationSection ps = c.getConfigurationSection("sell.prices");
        if (ps != null) {
            for (String key : ps.getKeys(false)) {
                Material m = Material.matchMaterial(key);
                if (m == null) {
                    log.warning("config.yml sell.prices: unknown item '" + key + "'; skipped.");
                    continue;
                }
                double p = ps.getDouble(key);
                if (p > 0 && Double.isFinite(p)) prices.put(m, p);
            }
        }

        derivePrices(prices, recipes);

        Map<Material, Fertilizer> fertilizers = new EnumMap<>(Material.class);
        ConfigurationSection fs = c.getConfigurationSection("fertilizer.items");
        if (fs != null) {
            for (String key : fs.getKeys(false)) {
                Material m = Material.matchMaterial(key);
                ConfigurationSection f = fs.getConfigurationSection(key);
                if (!Materials.isItem(m) || f == null) {
                    log.warning("config.yml fertilizer.items." + key + ": not an item; skipped.");
                    continue;
                }
                int speed = f.getInt("speed", 25), minutes = f.getInt("minutes", 15);
                if (speed > 0 && minutes > 0) fertilizers.put(m, new Fertilizer(m, speed, minutes));
            }
        }

        ConfigurationSection snd = c.getConfigurationSection("sounds");
        Sounds sounds = new Sounds(sound(snd, "place"), sound(snd, "pickup"), sound(snd, "upgrade"), sound(snd, "sell"),
                sound(snd, "fertilize"), sound(snd, "click"), sound(snd, "error"));

        double maxHours = c.getDouble("away.max-hours", 24);
        return new MinionsSettings(
                c.getBoolean("auto-reload", true),
                Math.max(0, c.getInt("limits.default", 5)),
                Collections.unmodifiableSet(worlds),
                Math.max(1, Math.min(4, c.getInt("field.radius", 2))),
                c.getBoolean("field.show-crops", true),
                (float) Math.max(0.1, c.getDouble("field.view-range", 0.6)),
                Math.max(0, c.getInt("field.regrow-ticks", 40)),
                c.getBoolean("field.protect-farmland", true),
                c.getBoolean("field.needs-water", true),
                c.getBoolean("field.harvest-particles", true),
                (float) Math.max(0, c.getDouble("field.harvest-volume", 0.35)),
                c.getBoolean("away.enabled", true),
                maxHours > 0 && Double.isFinite(maxHours) ? (long) (maxHours * 3_600_000L) : 0,
                c.getBoolean("sell.enabled", true),
                c.getString("sell.currency", "vault"),
                priceSource(c.getString("sell.source", "both"), log),
                Collections.unmodifiableMap(prices),
                Price.fromConfig(c.get("auto-sell.price")),
                Math.max(0, Math.min(1, c.getDouble("auto-sell.rate", 0.9))),
                Math.max(1, c.getInt("auto-sell.payout-minutes", 5)),
                Price.fromConfig(c.get("auto-smelt.price")),
                Price.fromConfig(c.get("auto-block.price")),
                recipes,
                Price.fromConfig(c.get("filter.price")),
                Collections.unmodifiableMap(fertilizers),
                Math.max(1, c.getInt("fertilizer.max-minutes", 1440)),
                Math.max(10, c.getInt("storage.autosave-seconds", 60)),
                c.getBoolean("hologram.enabled", true),
                c.getDouble("hologram.height", 1.25),
                sounds);
    }

    /** {@code auto-smelt.items} (item: what it smelts into) and {@code auto-block.items} (item: "BLOCK" or "BLOCK 4"). */
    private static Recipes recipes(FileConfiguration c, Logger log) {
        Map<Material, Material> smelt = new LinkedHashMap<>();
        ConfigurationSection ss = c.getConfigurationSection("auto-smelt.items");
        if (ss != null) {
            for (String key : ss.getKeys(false)) {
                String value = ss.getString(key, "").trim();
                if (value.equalsIgnoreCase("none")) continue;
                Material from = Material.matchMaterial(key), to = Material.matchMaterial(value);
                if (!Materials.isItem(from) || !Materials.isItem(to) || from == to) {
                    log.warning("config.yml auto-smelt.items." + key + ": '" + value + "' isn't item: item; skipped.");
                    continue;
                }
                smelt.put(from, to);
            }
        }
        Map<Material, Recipes.Compact> blocks = new LinkedHashMap<>();
        ConfigurationSection bs = c.getConfigurationSection("auto-block.items");
        if (bs != null) {
            for (String key : bs.getKeys(false)) {
                String value = bs.getString(key, "").trim();
                if (value.equalsIgnoreCase("none")) continue;
                Material item = Material.matchMaterial(key);
                Recipes.Compact compact = Recipes.parseCompact(value);
                if (!Materials.isItem(item) || compact == null || compact.block() == item) {
                    log.warning("config.yml auto-block.items." + key + ": '" + value + "' isn't a block like HAY_BLOCK "
                            + "(or HAY_BLOCK 4 for another amount); skipped.");
                    continue;
                }
                blocks.put(item, compact);
            }
        }
        return new Recipes(smelt, blocks);
    }

    /**
     * Prices for what the upgrades make, where {@code sell.prices} doesn't list them: a smelted item sells like the
     * raw one, a block like the items it is made of. (Servers that had config.yml before these upgrades get them too.)
     */
    static void derivePrices(Map<Material, Double> prices, Recipes recipes) {
        for (var e : recipes.smelt().entrySet()) {
            Double raw = prices.get(e.getKey());
            if (raw != null && !prices.containsKey(e.getValue())) prices.put(e.getValue(), raw);
        }
        for (var e : recipes.blocks().entrySet()) {
            Double item = prices.get(e.getKey());
            if (item != null && !prices.containsKey(e.getValue().block())) prices.put(e.getValue().block(), item * e.getValue().amount());
        }
    }

    private static PriceSource priceSource(String text, Logger log) {
        String s = text.trim().toUpperCase(Locale.ROOT);
        if (s.equals("CONFIG")) return PriceSource.BBMINIONS;
        try {
            return PriceSource.valueOf(s);
        } catch (IllegalArgumentException e) {
            log.warning("config.yml sell.source: unknown source '" + text + "' (use both, essentials or bbminions); using both.");
            return PriceSource.BOTH;
        }
    }

    /** What buying an upgrade costs. */
    public Price upgradePrice(Upgrade u) {
        return switch (u) {
            case AUTO_SELL -> autoSellPrice;
            case AUTO_SMELT -> autoSmeltPrice;
            case AUTO_BLOCK -> autoBlockPrice;
            case ITEM_FILTER -> filterPrice;
        };
    }

    private static SoundEffect sound(ConfigurationSection s, String key) {
        return s == null ? SoundEffect.NONE : SoundEffect.parse(s.getString(key, ""));
    }

    /** Unit sell price in {@code sell.prices} (0 = none). Selling goes through {@code SellPrices}, which may ask Essentials. */
    public double price(Material item) {
        return prices.getOrDefault(item, 0.0);
    }

    public boolean isDisabled(String world) {
        return world != null && disabledWorlds.contains(world.toLowerCase(Locale.ROOT));
    }

    /** The fertilizers, strongest first. */
    public List<Fertilizer> fertilizerList() {
        return fertilizers.values().stream()
                .sorted((a, b) -> Integer.compare(b.speed() * b.minutes(), a.speed() * a.minutes())).toList();
    }
}
