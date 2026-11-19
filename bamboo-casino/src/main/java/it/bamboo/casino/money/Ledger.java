package it.bamboo.casino.money;

import it.bamboo.core.BambooCore;
import it.bamboo.core.storage.AsyncWriter;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;

/**
 * {@code ledger.yml}: crash safety for the money in play.
 * <ul>
 *     <li>{@code open}: stakes taken for rounds that are still running. A round settles its stake before paying.
 *     Stakes still open at startup belong to rounds a crash interrupted: they become refunds.</li>
 *     <li>{@code owed}: money a player is owed but could not receive (offline, currency unavailable): paid on join.</li>
 * </ul>
 * Written in the background after every change; main thread only.
 */
public final class Ledger {

    public record Owed(String id, String currency, double amount, String reason) {
    }

    private record Open(UUID player, String name, String table, String currency, double amount, long time) {
    }

    private final JavaPlugin plugin;
    private final File file;
    private final Map<String, Open> open = new LinkedHashMap<>();
    private final Map<UUID, Map<String, Owed>> owed = new LinkedHashMap<>();
    private int recovered;

    public Ledger(JavaPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "ledger.yml");
        load();
    }

    private void load() {
        if (!file.exists()) return;
        YamlConfiguration y = new YamlConfiguration();
        try {
            y.load(file);
        } catch (Exception e) {
            plugin.getLogger().log(Level.SEVERE, "ledger.yml could not be read; it was renamed and a new one started. "
                    + "Check it by hand for refunds players are owed.", e);
            File broken = new File(file.getParentFile(), "ledger-broken-" + System.currentTimeMillis() + ".yml");
            if (!file.renameTo(broken)) plugin.getLogger().warning("Could not rename ledger.yml.");
            return;
        }
        ConfigurationSection ow = y.getConfigurationSection("owed");
        if (ow != null) {
            for (String uuid : ow.getKeys(false)) {
                ConfigurationSection p = ow.getConfigurationSection(uuid);
                UUID id = parse(uuid);
                if (p == null || id == null) continue;
                for (String key : p.getKeys(false)) {
                    ConfigurationSection e = p.getConfigurationSection(key);
                    if (e == null) continue;
                    owedOf(id).put(key, new Owed(key, e.getString("currency", "vault"), e.getDouble("amount"), e.getString("reason", "")));
                }
            }
        }
        // Rounds a crash or kill interrupted: give the stake back.
        ConfigurationSection op = y.getConfigurationSection("open");
        if (op != null) {
            for (String key : op.getKeys(false)) {
                ConfigurationSection e = op.getConfigurationSection(key);
                UUID id = e == null ? null : parse(e.getString("player", ""));
                if (id == null) continue;
                double amount = e.getDouble("amount");
                owedOf(id).put("r-" + key, new Owed("r-" + key, e.getString("currency", "vault"), amount,
                        "refund:" + e.getString("table", "?")));
                recovered++;
                plugin.getLogger().warning("Round of " + e.getString("name", id.toString()) + " (" + e.getString("table") + ", "
                        + amount + " " + e.getString("currency") + ") was interrupted by a server stop; it will be refunded on join.");
            }
            save();
        }
    }

    private static UUID parse(String s) {
        try {
            return UUID.fromString(s);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private Map<String, Owed> owedOf(UUID id) {
        return owed.computeIfAbsent(id, k -> new LinkedHashMap<>());
    }

    /** Interrupted rounds found at startup (for the enable log). */
    public int recovered() {
        return recovered;
    }

    // ------------------------------------------------------------------ open stakes

    void open(Stake s) {
        open.put(s.id(), new Open(s.player(), s.playerName(), s.table(), s.currency(), s.amount(), System.currentTimeMillis()));
        save();
    }

    void update(Stake s) {
        Open o = open.get(s.id());
        if (o == null) return;
        open.put(s.id(), new Open(o.player, o.name, o.table, o.currency, s.amount(), o.time));
        save();
    }

    void close(Stake s) {
        if (open.remove(s.id()) != null) save();
    }

    // ------------------------------------------------------------------ owed money

    void owe(UUID player, String currency, double amount, String reason) {
        if (amount <= 0) return;
        String id = Long.toString(System.nanoTime(), 36);
        owedOf(player).put(id, new Owed(id, currency, amount, reason));
        save();
    }

    public List<Owed> owedTo(UUID player) {
        Map<String, Owed> m = owed.get(player);
        return m == null ? List.of() : new ArrayList<>(m.values());
    }

    void paid(UUID player, String owedId) {
        Map<String, Owed> m = owed.get(player);
        if (m == null || m.remove(owedId) == null) return;
        if (m.isEmpty()) owed.remove(player);
        save();
    }

    // ------------------------------------------------------------------ file

    private String serialize() {
        YamlConfiguration y = new YamlConfiguration();
        y.options().setHeader(List.of("bbCasino ledger: money in play and money owed to players. Don't edit while the server runs."));
        for (Map.Entry<String, Open> e : open.entrySet()) {
            String base = "open." + e.getKey();
            Open o = e.getValue();
            y.set(base + ".player", o.player.toString());
            y.set(base + ".name", o.name);
            y.set(base + ".table", o.table);
            y.set(base + ".currency", o.currency);
            y.set(base + ".amount", o.amount);
            y.set(base + ".time", o.time);
        }
        for (Map.Entry<UUID, Map<String, Owed>> p : owed.entrySet()) {
            for (Owed o : p.getValue().values()) {
                String base = "owed." + p.getKey() + "." + o.id();
                y.set(base + ".currency", o.currency());
                y.set(base + ".amount", o.amount());
                y.set(base + ".reason", o.reason());
            }
        }
        return y.saveToString();
    }

    private void save() {
        BambooCore core = BambooCore.getOrNull();
        if (core != null && core.isEnabled()) core.writer().write(file, serialize());
        else saveNow();
    }

    public void saveNow() {
        AsyncWriter.writeNow(file, serialize(), plugin.getLogger());
    }
}
