package it.bamboo.minions.storage;

import it.bamboo.core.storage.SqlDatabase;
import it.bamboo.core.util.BlockPos;
import it.bamboo.minions.model.Minion;
import it.bamboo.minions.model.Storage;
import it.bamboo.minions.model.Upgrade;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * {@code data/minions.db} (SQLite): one row per placed minion. Rows are written in batches from snapshots taken on the
 * main thread, on bbCore's single database thread, so writes never overtake each other.
 */
public final class MinionRepository {

    private static final String COLUMNS = "id, owner, owner_name, type, tier, world, x, y, z, placed, last_worked, "
            + "progress, spots, fuel_bonus, fuel_until, auto_sell, auto_sell_on, earnings, harvests, storage, upgrades, discarded";

    /** A minion's row, copied on the main thread so the database thread never reads live objects. */
    public record Snapshot(String id, String owner, String ownerName, String type, int tier, String world, int x, int y,
                           int z, long placed, long lastWorked, double progress, int spots, int fuelBonus,
                           long fuelUntil, boolean autoSell, boolean autoSellOn, double earnings, long harvests,
                           String storage, String upgrades, String discarded) {

        public static Snapshot of(Minion m) {
            BlockPos p = m.pos();
            return new Snapshot(m.id().toString(), m.owner().toString(), m.ownerName(), m.type(), m.tier(),
                    p.world().toString(), p.x(), p.y(), p.z(), m.placed(), m.lastWorked(), m.progress(), m.spots(),
                    m.fuelBonus(), m.fuelUntil(), m.has(Upgrade.AUTO_SELL), m.isOn(Upgrade.AUTO_SELL), m.earnings(),
                    m.harvests(), m.storage().encode(), m.encodeUpgrades(), m.encodeDiscarded());
        }
    }

    private final Logger log;
    private final SqlDatabase db;

    public MinionRepository(JavaPlugin plugin) throws SQLException {
        this.log = plugin.getLogger();
        this.db = new SqlDatabase(plugin, new File(plugin.getDataFolder(), "data/minions.db"));
        db.sync(c -> {
            try (Statement s = c.createStatement()) {
                s.execute("CREATE TABLE IF NOT EXISTS minions (id TEXT PRIMARY KEY, owner TEXT NOT NULL, owner_name TEXT, "
                        + "type TEXT NOT NULL, tier INTEGER NOT NULL, world TEXT NOT NULL, x INTEGER NOT NULL, "
                        + "y INTEGER NOT NULL, z INTEGER NOT NULL, placed INTEGER NOT NULL, last_worked INTEGER NOT NULL, "
                        + "progress REAL NOT NULL DEFAULT 0, spots INTEGER NOT NULL DEFAULT -1, "
                        + "fuel_bonus INTEGER NOT NULL DEFAULT 0, fuel_until INTEGER NOT NULL DEFAULT 0, "
                        + "auto_sell INTEGER NOT NULL DEFAULT 0, auto_sell_on INTEGER NOT NULL DEFAULT 0, "
                        + "earnings REAL NOT NULL DEFAULT 0, harvests INTEGER NOT NULL DEFAULT 0, storage TEXT NOT NULL DEFAULT '', "
                        + "upgrades TEXT NOT NULL DEFAULT '', discarded TEXT NOT NULL DEFAULT '')");
                s.execute("CREATE INDEX IF NOT EXISTS minions_owner ON minions(owner)");
            }
            // Databases made before the column existed (auto-sell only, in its own columns).
            addColumnIfMissing(c, "upgrades", "TEXT NOT NULL DEFAULT ''");
            addColumnIfMissing(c, "discarded", "TEXT NOT NULL DEFAULT ''");
            return null;
        });
    }

    /** Every saved minion (startup). Rows that can't be read are skipped with a warning. */
    public List<Minion> loadAll() throws SQLException {
        return db.sync(c -> {
            List<Minion> out = new ArrayList<>();
            try (Statement s = c.createStatement(); ResultSet r = s.executeQuery("SELECT " + COLUMNS + " FROM minions")) {
                while (r.next()) {
                    try {
                        BlockPos pos = new BlockPos(UUID.fromString(r.getString("world")), r.getInt("x"), r.getInt("y"), r.getInt("z"));
                        Minion m = new Minion(UUID.fromString(r.getString("id")), UUID.fromString(r.getString("owner")),
                                r.getString("owner_name"), r.getString("type"), r.getInt("tier"), pos, r.getLong("placed"),
                                Storage.decode(r.getString("storage")));
                        String upgrades = r.getString("upgrades");
                        if ((upgrades == null || upgrades.isBlank()) && r.getInt("auto_sell") != 0) {
                            upgrades = Upgrade.AUTO_SELL.id() + (r.getInt("auto_sell_on") != 0 ? ":on" : ":off");
                        }
                        m.load(r.getLong("last_worked"), r.getDouble("progress"), r.getInt("spots"), r.getInt("fuel_bonus"),
                                r.getLong("fuel_until"), upgrades, r.getString("discarded"), r.getDouble("earnings"), r.getLong("harvests"));
                        out.add(m);
                    } catch (IllegalArgumentException e) {
                        log.warning("Skipped a damaged minion row (" + r.getString("id") + "): " + e.getMessage());
                    }
                }
            }
            return out;
        });
    }

    /** Inserts or updates these rows in one transaction; {@code blocking} waits for it (shutdown). */
    public void save(List<Snapshot> rows, boolean blocking) {
        if (rows.isEmpty()) return;
        SqlDatabase.SqlAction write = c -> SqlDatabase.transaction(c, conn -> upsert(conn, rows));
        if (!blocking) {
            db.execute(write);
            return;
        }
        try {
            db.sync(c -> {
                write.run(c);
                return null;
            });
        } catch (SQLException e) {
            log.log(Level.SEVERE, "Could not save " + rows.size() + " minions", e);
        }
    }

    private static void upsert(java.sql.Connection c, List<Snapshot> rows) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("INSERT OR REPLACE INTO minions (" + COLUMNS + ") "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
            for (Snapshot s : rows) {
                int i = 1;
                ps.setString(i++, s.id());
                ps.setString(i++, s.owner());
                ps.setString(i++, s.ownerName());
                ps.setString(i++, s.type());
                ps.setInt(i++, s.tier());
                ps.setString(i++, s.world());
                ps.setInt(i++, s.x());
                ps.setInt(i++, s.y());
                ps.setInt(i++, s.z());
                ps.setLong(i++, s.placed());
                ps.setLong(i++, s.lastWorked());
                ps.setDouble(i++, s.progress());
                ps.setInt(i++, s.spots());
                ps.setInt(i++, s.fuelBonus());
                ps.setLong(i++, s.fuelUntil());
                ps.setInt(i++, s.autoSell() ? 1 : 0);
                ps.setInt(i++, s.autoSellOn() ? 1 : 0);
                ps.setDouble(i++, s.earnings());
                ps.setLong(i++, s.harvests());
                ps.setString(i++, s.storage());
                ps.setString(i++, s.upgrades());
                ps.setString(i, s.discarded());
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    private static void addColumnIfMissing(java.sql.Connection c, String column, String definition) throws SQLException {
        try (Statement s = c.createStatement(); ResultSet r = s.executeQuery("PRAGMA table_info(minions)")) {
            while (r.next()) if (column.equalsIgnoreCase(r.getString("name"))) return;
        }
        try (Statement s = c.createStatement()) {
            s.execute("ALTER TABLE minions ADD COLUMN " + column + " " + definition);
        }
    }

    public void delete(UUID id) {
        db.execute(c -> {
            try (PreparedStatement ps = c.prepareStatement("DELETE FROM minions WHERE id = ?")) {
                ps.setString(1, id.toString());
                ps.executeUpdate();
            }
        });
    }

    /** Waits for the queued writes, then closes the database. */
    public void close() {
        db.close();
    }
}
