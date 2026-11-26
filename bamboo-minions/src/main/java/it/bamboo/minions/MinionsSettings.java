package it.bamboo.minions;

import it.bamboo.core.economy.Price;
import it.bamboo.core.util.SoundEffect;
import it.bamboo.minions.model.Materials;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.Collections;
import java.util.EnumMap;
import java.util.HashSet;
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
        Map<Material, Double> prices,
        Price autoSellPrice,
        double autoSellRate,
        int payoutMinutes,
        Map<Material, Fertilizer> fertilizers,
        int maxFertilizerMinutes,
        int autosaveSeconds,
        boolean hologram,
        double hologramHeight,
        Sounds sounds) {

    /** One fertilizer item: {@code speed}% faster for {@code minutes}. */
    public record Fertilizer(Material item, int speed, int minutes) {
    }

    public record Sounds(SoundEffect place, SoundEffect pickup, SoundEffect upgrade, SoundEffect sell,
                         SoundEffect fertilize, SoundEffect click, SoundEffect error) {
    }

    public static MinionsSettings load(FileConfiguration c, Logger log) {
        Set<String> worlds = new HashSet<>();
        for (String w : c.getStringList("disabled-worlds")) worlds.add(w.toLowerCase(Locale.ROOT));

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
                Collections.unmodifiableMap(prices),
                Price.fromConfig(c.get("auto-sell.price")),
                Math.max(0, Math.min(1, c.getDouble("auto-sell.rate", 0.9))),
                Math.max(1, c.getInt("auto-sell.payout-minutes", 5)),
                Collections.unmodifiableMap(fertilizers),
                Math.max(1, c.getInt("fertilizer.max-minutes", 1440)),
                Math.max(10, c.getInt("storage.autosave-seconds", 60)),
                c.getBoolean("hologram.enabled", true),
                c.getDouble("hologram.height", 1.25),
                sounds);
    }

    private static SoundEffect sound(ConfigurationSection s, String key) {
        return s == null ? SoundEffect.NONE : SoundEffect.parse(s.getString(key, ""));
    }

    /** Unit sell price (0 = can't be sold). */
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
