package it.bamboo.core.economy;

import it.bamboo.core.economy.builtin.ExpLevelCurrency;
import it.bamboo.core.economy.builtin.ExpPointsCurrency;
import it.bamboo.core.economy.builtin.ItemCurrency;
import it.bamboo.core.economy.builtin.PlaceholderCurrency;
import it.bamboo.core.economy.builtin.PlayerPointsCurrency;
import it.bamboo.core.economy.builtin.VaultHook;
import it.bamboo.core.text.PapiHook;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.event.server.PluginEnableEvent;
import org.bukkit.event.server.ServiceRegisterEvent;
import org.bukkit.event.server.ServiceUnregisterEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * All currencies known to the server, by id.
 * <p>
 * Built-ins are (re)created from BambooCore's {@code config.yml} on reload. External currencies registered by
 * other plugins survive reloads and are removed automatically when their plugin disables.
 */
public final class CurrencyRegistry implements Listener {

    private static final Map<String, String> ALIASES = Map.of(
            "money", "vault", "economy", "vault", "eco", "vault",
            "xp", "exp_levels", "exp", "exp_levels", "levels", "exp_levels",
            "points", "playerpoints");

    private final JavaPlugin core;
    private final Map<String, Currency> builtIns = new ConcurrentHashMap<>();
    private final Map<String, Currency> external = new ConcurrentHashMap<>();
    private final Map<String, Plugin> externalOwners = new ConcurrentHashMap<>();

    public CurrencyRegistry(JavaPlugin core) {
        this.core = core;
    }

    /** Rebuilds the built-in currencies from BambooCore's config. */
    public void reload() {
        FileConfiguration cfg = core.getConfig();
        ConfigurationSection root = cfg.getConfigurationSection("currencies");
        Map<String, Currency> fresh = new LinkedHashMap<>();

        ConfigurationSection vault = root == null ? null : root.getConfigurationSection("vault");
        if (vault == null || vault.getBoolean("enabled", true)) {
            if (VaultHook.isPresent()) {
                CurrencyStyle style = CurrencyStyle.from(vault,
                        new CurrencyStyle("Vault money", "Coin", "Coins", "&6{amount} {name}", Material.GOLD_INGOT));
                fresh.put("vault", VaultHook.create(style, vault == null || vault.getBoolean("use-economy-format", true)));
            } else {
                core.getLogger().info("Vault not found: the 'vault' currency is disabled.");
            }
        }

        ConfigurationSection lv = root == null ? null : root.getConfigurationSection("exp_levels");
        if (lv == null || lv.getBoolean("enabled", true)) {
            fresh.put("exp_levels", new ExpLevelCurrency(CurrencyStyle.from(lv,
                    new CurrencyStyle("XP levels", "Level", "Levels", "&a{amount} {name}", Material.EXPERIENCE_BOTTLE))));
        }

        ConfigurationSection pts = root == null ? null : root.getConfigurationSection("exp_points");
        if (pts == null || pts.getBoolean("enabled", true)) {
            fresh.put("exp_points", new ExpPointsCurrency(CurrencyStyle.from(pts,
                    new CurrencyStyle("XP points", "XP point", "XP points", "&a{amount} {name}", Material.LIME_DYE))));
        }

        ConfigurationSection pp = root == null ? null : root.getConfigurationSection("playerpoints");
        if ((pp == null || pp.getBoolean("enabled", true)) && Bukkit.getPluginManager().getPlugin("PlayerPoints") != null) {
            fresh.put("playerpoints", new PlayerPointsCurrency(CurrencyStyle.from(pp,
                    new CurrencyStyle("PlayerPoints", "Point", "Points", "&b{amount} {name}", Material.SUNFLOWER))));
        }

        ConfigurationSection items = root == null ? null : root.getConfigurationSection("items");
        if (items != null) {
            for (String key : items.getKeys(false)) {
                ConfigurationSection s = items.getConfigurationSection(key);
                if (s == null) continue;
                Material mat = Material.matchMaterial(s.getString("material", ""));
                if (mat == null || !mat.isItem()) {
                    core.getLogger().warning("Item currency '" + key + "' has an invalid material; skipped.");
                    continue;
                }
                String id = key.toLowerCase(Locale.ROOT);
                CurrencyStyle style = CurrencyStyle.from(s, new CurrencyStyle(key, key, key, "&f{amount} {name}", mat));
                fresh.put("item:" + id, new ItemCurrency(id, style, mat, s.getString("match-name", ""), s.getInt("custom-model-data", 0)));
            }
        }

        ConfigurationSection custom = root == null ? null : root.getConfigurationSection("custom");
        if (custom != null) {
            for (String key : custom.getKeys(false)) {
                ConfigurationSection s = custom.getConfigurationSection(key);
                if (s == null || !s.getBoolean("enabled", true)) continue;
                String placeholder = s.getString("balance", "").trim();
                List<String> take = commands(s, "take");
                List<String> give = commands(s, "give");
                if (placeholder.indexOf('%') < 0 || take.isEmpty() || give.isEmpty()) {
                    core.getLogger().warning("Custom currency '" + key + "' needs 'balance' (a %placeholder%), 'take' and 'give'; skipped.");
                    continue;
                }
                String id = key.toLowerCase(Locale.ROOT);
                CurrencyStyle style = CurrencyStyle.from(s, new CurrencyStyle(key, key, key, "&f{amount} {name}", Material.SUNFLOWER));
                PlaceholderCurrency.Settings settings = new PlaceholderCurrency.Settings(placeholder, take, give,
                        s.getBoolean("whole-number", true), s.getBoolean("verify", true), s.getString("plugin", ""));
                fresh.put("custom:" + id, new PlaceholderCurrency(id, style, settings, core.getLogger()));
                if (!PapiHook.isAvailable()) {
                    core.getLogger().warning("Custom currency '" + key + "' needs PlaceholderAPI, which is not installed.");
                }
            }
        }

        builtIns.clear();
        builtIns.putAll(fresh);
    }

    /** A command or a list of commands; blank entries dropped, a leading '/' removed. */
    private static List<String> commands(ConfigurationSection s, String key) {
        List<String> raw = s.isList(key) ? s.getStringList(key) : List.of(s.getString(key, ""));
        List<String> out = new ArrayList<>(raw.size());
        for (String c : raw) {
            String t = c == null ? "" : c.trim();
            if (t.startsWith("/")) t = t.substring(1);
            if (!t.isEmpty()) out.add(t);
        }
        return out;
    }

    /**
     * Registers a currency provided by another plugin. Its id must not clash with a built-in one.
     * It is removed automatically when {@code owner} disables.
     *
     * @return false if the id is already taken
     */
    public boolean register(Plugin owner, Currency currency) {
        String id = normalize(currency.id());
        if (builtIns.containsKey(id) || external.containsKey(id)) {
            core.getLogger().warning(owner.getName() + " tried to register currency '" + id + "', which already exists.");
            return false;
        }
        external.put(id, currency);
        externalOwners.put(id, owner);
        core.getLogger().info("Registered currency '" + id + "' from " + owner.getName() + ".");
        return true;
    }

    public void unregister(String id) {
        String n = normalize(id);
        external.remove(n);
        externalOwners.remove(n);
    }

    /** @return the currency for an id or alias ({@code money -> vault}, {@code xp -> exp_levels}), or null. */
    public Currency get(String id) {
        if (id == null) return null;
        String n = normalize(id);
        n = ALIASES.getOrDefault(n, n);
        Currency c = builtIns.get(n);
        return c != null ? c : external.get(n);
    }

    /** All currencies, sorted by id (stable order for GUIs). */
    public List<Currency> all() {
        List<Currency> list = new ArrayList<>(builtIns.size() + external.size());
        list.addAll(builtIns.values());
        list.addAll(external.values());
        list.sort(Comparator.comparing(Currency::id));
        return list;
    }

    public Collection<String> ids() {
        List<String> ids = new ArrayList<>();
        for (Currency c : all()) ids.add(c.id());
        return ids;
    }

    private static String normalize(String id) {
        return id.trim().toLowerCase(Locale.ROOT);
    }

    // ------------------------------------------------------------ lifecycle hooks

    @EventHandler
    public void onPluginDisable(PluginDisableEvent event) {
        externalOwners.entrySet().removeIf(e -> {
            if (e.getValue().equals(event.getPlugin())) {
                external.remove(e.getKey());
                return true;
            }
            return false;
        });
        if ("PlayerPoints".equals(event.getPlugin().getName()) && builtIns.get("playerpoints") instanceof PlayerPointsCurrency pp) {
            pp.reset();
        }
    }

    @EventHandler
    public void onPluginEnable(PluginEnableEvent event) {
        // PlayerPoints installed or reloaded at runtime: pick it up without a server restart.
        if ("PlayerPoints".equals(event.getPlugin().getName())) {
            if (builtIns.get("playerpoints") instanceof PlayerPointsCurrency pp) pp.reset();
            else reload();
        }
    }

    @EventHandler
    public void onServiceRegister(ServiceRegisterEvent event) {
        invalidateVaultIfEconomy(event.getProvider().getService().getName());
    }

    @EventHandler
    public void onServiceUnregister(ServiceUnregisterEvent event) {
        invalidateVaultIfEconomy(event.getProvider().getService().getName());
    }

    private void invalidateVaultIfEconomy(String serviceClassName) {
        // Compare by name so this listener never loads Vault classes on servers without Vault.
        if (!"net.milkbowl.vault.economy.Economy".equals(serviceClassName)) return;
        Currency vault = builtIns.get("vault");
        if (vault != null) VaultHook.invalidate(vault);
    }
}
