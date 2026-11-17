package it.bamboo.battlepass.storage;

import it.bamboo.battlepass.model.Lane;
import it.bamboo.battlepass.model.Pass;
import it.bamboo.battlepass.model.Reward;
import it.bamboo.battlepass.model.XpCurve;
import it.bamboo.battlepass.util.Dates;
import it.bamboo.core.economy.Price;
import it.bamboo.core.util.Numbers;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.inventory.ItemStack;

import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.logging.Logger;

/**
 * Reads and writes {@code passes.yml}:
 * <pre>
 * passes:
 *   season-1:
 *     name: "&6&lSeason 1"
 *     enabled: true
 *     start: "2026-12-01"          # optional
 *     end: "2027-02-01 18:00"      # optional
 *     levels: 30
 *     xp: {per-level: 1000, increase-per-level: 0}
 *     premium:
 *       permission: ""             # empty: bbbattlepass.premium.&lt;id&gt;
 *       price: [{currency: vault, amount: 50000}]
 *     rewards:
 *       '1':
 *         free:
 *           name: "&fStarter kit"
 *           icon: CHEST
 *           items: ["DIAMOND 16", ...]     # "MATERIAL amount", or full items saved by the editor
 *           commands: ["eco give {player} 100"]
 *           currencies: [{currency: vault, amount: 1000}]
 *         premium: {...}
 * </pre>
 * Items without custom data are written as {@code "MATERIAL amount"} so hand-written files stay readable.
 */
public final class PassCodec {

    private PassCodec() {
    }

    public static Map<String, Pass> read(ConfigurationSection root, ZoneId zone, Logger log) {
        Map<String, Pass> out = new LinkedHashMap<>();
        ConfigurationSection passes = root.getConfigurationSection("passes");
        if (passes == null) return out;
        for (String id : passes.getKeys(false)) {
            ConfigurationSection s = passes.getConfigurationSection(id);
            if (s == null) continue;
            if (!Pass.isValidId(id)) {
                warn(log, "'" + id + "' is not a valid pass id (use a-z, 0-9, - and _, at most 32 characters); skipped.");
                continue;
            }
            out.put(id, readPass(id, s, zone, log));
        }
        return out;
    }

    private static Pass readPass(String id, ConfigurationSection s, ZoneId zone, Logger log) {
        Pass p = new Pass(id);
        p.setName(s.getString("name", id));
        p.setEnabled(s.getBoolean("enabled", true));
        p.setStart(date(s, "start", zone, id, log));
        p.setEnd(date(s, "end", zone, id, log));
        if (p.start() != null && p.end() != null && !p.end().isAfter(p.start())) {
            warn(log, id + ": end is not after start; the pass will never be active.");
        }
        p.setLevels(s.getInt("levels", 30));
        p.setCurve(new XpCurve(s.getLong("xp.per-level", 1000), s.getLong("xp.increase-per-level", 0)));
        p.setPremiumPermission(s.getString("premium.permission"));
        p.setPremiumPrice(Price.fromConfig(s.get("premium.price")));

        ConfigurationSection rewards = s.getConfigurationSection("rewards");
        if (rewards != null) {
            for (String key : rewards.getKeys(false)) {
                Integer level = Numbers.parseInt(key.trim());
                if (level == null || level < 1) {
                    warn(log, id + ": rewards." + key + " is not a level number; skipped.");
                    continue;
                }
                for (Lane lane : Lane.values()) {
                    ConfigurationSection r = rewards.getConfigurationSection(key + "." + lane.key());
                    if (r != null) p.setReward(level, lane, readReward(r, id + " level " + level + " " + lane.key(), log));
                }
            }
        }
        return p;
    }

    private static Reward readReward(ConfigurationSection r, String where, Logger log) {
        Reward reward = new Reward();
        reward.setName(r.getString("name"));
        Object icon = r.get("icon");
        if (icon instanceof ItemStack item) {
            reward.setIcon(item);
        } else if (icon != null) {
            ItemStack parsed = parseItem(String.valueOf(icon));
            if (parsed == null) warn(log, where + ": unknown icon '" + icon + "'.");
            else reward.setIcon(parsed);
        }
        for (Object o : r.getList("items", List.of())) {
            ItemStack item = o instanceof ItemStack i ? i : o == null ? null : parseItem(String.valueOf(o));
            if (item == null) warn(log, where + ": unknown item '" + o + "'; skipped.");
            else if (!reward.addItem(item)) warn(log, where + ": more than " + Reward.MAX_ITEMS + " items; the rest is skipped.");
        }
        for (String c : r.getStringList("commands")) reward.addCommand(c);
        reward.setCurrencies(Price.fromConfig(r.get("currencies")));
        return reward;
    }

    /** {@code "DIAMOND"} or {@code "DIAMOND 16"}; null if the material is not an item. */
    public static ItemStack parseItem(String text) {
        ItemSpec spec = parseSpec(text);
        if (spec == null || spec.material().isAir() || !spec.material().isItem()) return null;
        Material m = spec.material();
        return new ItemStack(m, Math.min(m.getMaxStackSize() * 36, spec.amount()));
    }

    /** Material and amount as written; no server needed, so it can be unit tested. */
    record ItemSpec(Material material, int amount) {
    }

    static ItemSpec parseSpec(String text) {
        if (text == null || text.isBlank()) return null;
        String[] parts = text.trim().split("\\s+");
        Material m = Material.matchMaterial(parts[0]);
        if (m == null || parts.length > 2) return null;
        int amount = 1;
        if (parts.length == 2) {
            Integer a = Numbers.parseInt(parts[1]);
            if (a == null || a < 1) return null;
            amount = a;
        }
        return new ItemSpec(m, amount);
    }

    // ------------------------------------------------------------------ write

    /** Replaces the {@code passes} section with these passes. */
    public static void write(ConfigurationSection root, Collection<Pass> passes, ZoneId zone) {
        root.set("passes", null);
        for (Pass p : passes) {
            String base = "passes." + p.id();
            root.set(base + ".name", p.name());
            root.set(base + ".enabled", p.enabled());
            root.set(base + ".start", Dates.format(p.start(), zone));
            root.set(base + ".end", Dates.format(p.end(), zone));
            root.set(base + ".levels", p.levels());
            root.set(base + ".xp.per-level", p.curve().perLevel());
            root.set(base + ".xp.increase-per-level", p.curve().increasePerLevel());
            root.set(base + ".premium.permission", p.customPremiumPermission() == null ? "" : p.customPremiumPermission());
            root.set(base + ".premium.price", p.premiumPrice().toConfig());
            // Rewards sorted by level, both lanes of a level together.
            Map<Integer, Map<Lane, Reward>> byLevel = new TreeMap<>();
            for (Lane lane : Lane.values()) {
                for (Map.Entry<Integer, Reward> e : p.rewards(lane).entrySet()) {
                    if (!e.getValue().isBlank()) byLevel.computeIfAbsent(e.getKey(), k -> new EnumMap<>(Lane.class)).put(lane, e.getValue());
                }
            }
            for (Map.Entry<Integer, Map<Lane, Reward>> e : byLevel.entrySet()) {
                for (Map.Entry<Lane, Reward> le : e.getValue().entrySet()) {
                    writeReward(root, base + ".rewards." + e.getKey() + "." + le.getKey().key(), le.getValue());
                }
            }
        }
    }

    private static void writeReward(ConfigurationSection root, String path, Reward r) {
        if (r.name() != null) root.set(path + ".name", r.name());
        ItemStack icon = r.icon();
        if (icon != null) root.set(path + ".icon", plain(icon) ? icon.getType().name() : icon);
        List<ItemStack> items = r.items();
        if (!items.isEmpty()) {
            List<Object> list = new ArrayList<>(items.size());
            for (ItemStack i : items) list.add(plain(i) ? i.getType().name() + " " + i.getAmount() : i);
            root.set(path + ".items", list);
        }
        if (!r.commands().isEmpty()) root.set(path + ".commands", r.commands());
        if (!r.currencies().isFree()) root.set(path + ".currencies", r.currencies().toConfig());
    }

    /** An item with nothing but a material and amount (no name, enchantments, ...). */
    private static boolean plain(ItemStack item) {
        return !item.hasItemMeta();
    }

    private static Instant date(ConfigurationSection s, String key, ZoneId zone, String id, Logger log) {
        String text = s.getString(key);
        if (text == null || text.isBlank()) return null;
        Instant i = Dates.parse(text, zone);
        if (i == null) warn(log, id + ": " + key + " '" + text + "' is not a date (use 2026-12-01 or 2026-12-01 18:00); ignored.");
        return i;
    }

    private static void warn(Logger log, String message) {
        if (log != null) log.warning("passes.yml " + message);
    }

    /** Lower-case id helper for commands. */
    public static String normalizeId(String id) {
        return id == null ? "" : id.trim().toLowerCase(Locale.ROOT);
    }
}
