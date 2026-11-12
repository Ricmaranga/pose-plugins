package it.bamboo.spawners.storage;

import it.bamboo.core.storage.SqlDatabase;
import it.bamboo.core.util.BlockPos;
import it.bamboo.spawners.model.SpawnerData;
import org.bukkit.Material;
import org.bukkit.entity.EntityType;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;

/**
 * SQLite persistence for spawners, their virtual storage and player unlocks.
 * <p>
 * Writes are snapshots taken on the main thread and executed on the database thread inside one transaction,
 * so a crash mid-save can never leave a spawner saved without its storage (or the reverse).
 */
public final class SpawnerRepository implements AutoCloseable {

    /** Immutable copy of a spawner for the database thread. */
    public record Snapshot(BlockPos pos, String entity, int level, int stack, String owner, boolean natural,
                           boolean virtual, boolean chestLink, String linkedChest, long xp, Map<String, Long> storage,
                           int storageTier, boolean filter, String discarded) {
        public static Snapshot of(SpawnerData d) {
            Map<String, Long> items = new HashMap<>();
            for (Map.Entry<Material, Long> e : d.storage().snapshot().entrySet()) items.put(e.getKey().name(), e.getValue());
            return new Snapshot(d.pos(), d.type().name(), d.level(), d.stack(),
                    d.owner() == null ? null : d.owner().toString(), d.natural(), d.hasVirtualStorage(), d.hasChestLink(),
                    d.linkedChest() == null ? null : d.linkedChest().serialize(), d.storage().xp(), items,
                    d.storageTier(), d.hasFilter(), encodeMaterials(d.discarded()));
        }
    }

    /** {@code "MUTTON,WHITE_WOOL"}, sorted so unchanged sets give identical text. */
    static String encodeMaterials(Set<Material> materials) {
        if (materials.isEmpty()) return null;
        List<String> names = new ArrayList<>();
        for (Material m : materials) names.add(m.name());
        Collections.sort(names);
        return String.join(",", names);
    }

    /** Unknown names (a material removed in a Minecraft update) are dropped. */
    static Set<Material> decodeMaterials(String text) {
        Set<Material> out = EnumSet.noneOf(Material.class);
        if (text == null || text.isBlank()) return out;
        for (String part : text.split(",")) {
            Material m = Material.getMaterial(part.trim().toUpperCase(Locale.ROOT));
            if (m != null) out.add(m);
        }
        return out;
    }

    /** One player's unlock row. */
    public record UnlockRow(UUID player, String unlock, boolean permanent, int credits) {
    }

    private final Plugin plugin;
    private final SqlDatabase db;

    public SpawnerRepository(Plugin plugin) throws SQLException {
        this.plugin = plugin;
        this.db = new SqlDatabase(plugin, new File(plugin.getDataFolder(), "spawners.db"));
        db.sync(c -> {
            try (Statement s = c.createStatement()) {
                s.execute("CREATE TABLE IF NOT EXISTS spawners (" +
                        "world TEXT NOT NULL, x INTEGER NOT NULL, y INTEGER NOT NULL, z INTEGER NOT NULL, " +
                        "entity TEXT NOT NULL, level INTEGER NOT NULL, stack INTEGER NOT NULL, owner TEXT, " +
                        "is_natural INTEGER NOT NULL DEFAULT 0, has_virtual INTEGER NOT NULL DEFAULT 0, " +
                        "chest_link INTEGER NOT NULL DEFAULT 0, linked_chest TEXT, xp INTEGER NOT NULL DEFAULT 0, " +
                        "PRIMARY KEY (world, x, y, z))");
                s.execute("CREATE TABLE IF NOT EXISTS storage (" +
                        "world TEXT NOT NULL, x INTEGER NOT NULL, y INTEGER NOT NULL, z INTEGER NOT NULL, " +
                        "material TEXT NOT NULL, amount INTEGER NOT NULL, PRIMARY KEY (world, x, y, z, material))");
                s.execute("CREATE TABLE IF NOT EXISTS unlocks (" +
                        "player TEXT NOT NULL, unlock TEXT NOT NULL, permanent INTEGER NOT NULL DEFAULT 0, " +
                        "credits INTEGER NOT NULL DEFAULT 0, PRIMARY KEY (player, unlock))");
                s.execute("CREATE INDEX IF NOT EXISTS idx_spawners_owner ON spawners(owner)");
                s.execute("CREATE TABLE IF NOT EXISTS meta (key TEXT PRIMARY KEY, value TEXT)");
                s.execute("INSERT OR IGNORE INTO meta(key, value) VALUES ('schema', '1')");
            }
            // Columns added after the first release; ALTER only what an older database is missing.
            Set<String> columns = new HashSet<>();
            try (Statement s = c.createStatement(); ResultSet rs = s.executeQuery("PRAGMA table_info(spawners)")) {
                while (rs.next()) columns.add(rs.getString("name").toLowerCase(Locale.ROOT));
            }
            try (Statement s = c.createStatement()) {
                if (!columns.contains("storage_tier")) s.execute("ALTER TABLE spawners ADD COLUMN storage_tier INTEGER NOT NULL DEFAULT 0");
                if (!columns.contains("has_filter")) s.execute("ALTER TABLE spawners ADD COLUMN has_filter INTEGER NOT NULL DEFAULT 0");
                if (!columns.contains("discarded")) s.execute("ALTER TABLE spawners ADD COLUMN discarded TEXT");
                s.execute("UPDATE meta SET value = '2' WHERE key = 'schema'");
            }
            return null;
        });
    }

    // ------------------------------------------------------------------ load (startup, blocking)

    public List<SpawnerData> loadAll() throws SQLException {
        return db.sync(c -> {
            Map<BlockPos, SpawnerData> map = new HashMap<>();
            try (Statement s = c.createStatement(); ResultSet rs = s.executeQuery("SELECT * FROM spawners")) {
                while (rs.next()) {
                    BlockPos pos;
                    EntityType type;
                    try {
                        pos = new BlockPos(UUID.fromString(rs.getString("world")), rs.getInt("x"), rs.getInt("y"), rs.getInt("z"));
                        type = EntityType.valueOf(rs.getString("entity").toUpperCase(Locale.ROOT));
                    } catch (IllegalArgumentException e) {
                        plugin.getLogger().warning("Skipping a spawner row with invalid data: " + e.getMessage());
                        continue;
                    }
                    String owner = rs.getString("owner");
                    UUID ownerId = null;
                    if (owner != null) {
                        try {
                            ownerId = UUID.fromString(owner);
                        } catch (IllegalArgumentException ignored) {
                            // corrupt owner: treat as unowned
                        }
                    }
                    SpawnerData d = new SpawnerData(pos, type, rs.getInt("level"), rs.getInt("stack"), ownerId, rs.getInt("is_natural") != 0);
                    d.setVirtualStorage(rs.getInt("has_virtual") != 0);
                    d.setChestLink(rs.getInt("chest_link") != 0);
                    d.setLinkedChest(BlockPos.parse(rs.getString("linked_chest")));
                    d.storage().setXp(rs.getLong("xp"));
                    d.setStorageTier(rs.getInt("storage_tier"));
                    d.setFilter(rs.getInt("has_filter") != 0);
                    d.setDiscarded(decodeMaterials(rs.getString("discarded")));
                    d.clearDirty();
                    map.put(pos, d);
                }
            }
            try (Statement s = c.createStatement(); ResultSet rs = s.executeQuery("SELECT * FROM storage")) {
                while (rs.next()) {
                    BlockPos pos;
                    try {
                        pos = new BlockPos(UUID.fromString(rs.getString("world")), rs.getInt("x"), rs.getInt("y"), rs.getInt("z"));
                    } catch (IllegalArgumentException e) {
                        continue;
                    }
                    SpawnerData d = map.get(pos);
                    Material m = Material.matchMaterial(rs.getString("material"));
                    if (d == null || m == null) continue;
                    d.storage().forceSet(m, rs.getLong("amount"));
                }
            }
            return new ArrayList<>(map.values());
        });
    }

    public List<UnlockRow> loadUnlocks() throws SQLException {
        return db.sync(c -> {
            List<UnlockRow> rows = new ArrayList<>();
            try (Statement s = c.createStatement(); ResultSet rs = s.executeQuery("SELECT * FROM unlocks")) {
                while (rs.next()) {
                    try {
                        rows.add(new UnlockRow(UUID.fromString(rs.getString("player")), rs.getString("unlock"),
                                rs.getInt("permanent") != 0, rs.getInt("credits")));
                    } catch (IllegalArgumentException ignored) {
                        // skip corrupt row
                    }
                }
            }
            return rows;
        });
    }

    // ------------------------------------------------------------------ writes

    /** Saves changed spawners and deletes removed ones in one transaction (async unless {@code blocking}). */
    public void write(List<Snapshot> changed, List<BlockPos> deleted, boolean blocking) {
        if (changed.isEmpty() && deleted.isEmpty()) return;
        SqlDatabase.SqlFunction<Void> job = c -> {
            SqlDatabase.transaction(c, tx -> {
                writeDeletes(tx, deleted);
                writeSnapshots(tx, changed);
            });
            return null;
        };
        if (blocking) {
            try {
                db.sync(job);
            } catch (SQLException e) {
                plugin.getLogger().log(Level.SEVERE, "Could not save spawners on shutdown!", e);
            }
        } else {
            db.async(job).exceptionally(t -> {
                plugin.getLogger().log(Level.SEVERE, "Could not save spawners", t);
                return null;
            });
        }
    }

    private static void writeDeletes(Connection c, List<BlockPos> deleted) throws SQLException {
        if (deleted.isEmpty()) return;
        try (PreparedStatement ds = c.prepareStatement("DELETE FROM spawners WHERE world=? AND x=? AND y=? AND z=?");
             PreparedStatement dst = c.prepareStatement("DELETE FROM storage WHERE world=? AND x=? AND y=? AND z=?")) {
            for (BlockPos p : deleted) {
                bindPos(ds, p, 1);
                ds.addBatch();
                bindPos(dst, p, 1);
                dst.addBatch();
            }
            ds.executeBatch();
            dst.executeBatch();
        }
    }

    private static void writeSnapshots(Connection c, List<Snapshot> changed) throws SQLException {
        if (changed.isEmpty()) return;
        try (PreparedStatement up = c.prepareStatement(
                "INSERT INTO spawners(world,x,y,z,entity,level,stack,owner,is_natural,has_virtual,chest_link,linked_chest,xp," +
                        "storage_tier,has_filter,discarded) " +
                        "VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?) ON CONFLICT(world,x,y,z) DO UPDATE SET " +
                        "entity=excluded.entity, level=excluded.level, stack=excluded.stack, owner=excluded.owner, " +
                        "is_natural=excluded.is_natural, has_virtual=excluded.has_virtual, chest_link=excluded.chest_link, " +
                        "linked_chest=excluded.linked_chest, xp=excluded.xp, storage_tier=excluded.storage_tier, " +
                        "has_filter=excluded.has_filter, discarded=excluded.discarded");
             PreparedStatement clear = c.prepareStatement("DELETE FROM storage WHERE world=? AND x=? AND y=? AND z=?");
             PreparedStatement ins = c.prepareStatement("INSERT INTO storage(world,x,y,z,material,amount) VALUES (?,?,?,?,?,?)")) {
            for (Snapshot s : changed) {
                bindPos(up, s.pos(), 1);
                up.setString(5, s.entity());
                up.setInt(6, s.level());
                up.setInt(7, s.stack());
                up.setString(8, s.owner());
                up.setInt(9, s.natural() ? 1 : 0);
                up.setInt(10, s.virtual() ? 1 : 0);
                up.setInt(11, s.chestLink() ? 1 : 0);
                up.setString(12, s.linkedChest());
                up.setLong(13, s.xp());
                up.setInt(14, s.storageTier());
                up.setInt(15, s.filter() ? 1 : 0);
                up.setString(16, s.discarded());
                up.addBatch();
                bindPos(clear, s.pos(), 1);
                clear.addBatch();
            }
            up.executeBatch();
            clear.executeBatch();
            for (Snapshot s : changed) {
                for (Map.Entry<String, Long> e : s.storage().entrySet()) {
                    bindPos(ins, s.pos(), 1);
                    ins.setString(5, e.getKey());
                    ins.setLong(6, e.getValue());
                    ins.addBatch();
                }
            }
            ins.executeBatch();
        }
    }

    private static void bindPos(PreparedStatement ps, BlockPos p, int start) throws SQLException {
        ps.setString(start, p.world().toString());
        ps.setInt(start + 1, p.x());
        ps.setInt(start + 2, p.y());
        ps.setInt(start + 3, p.z());
    }

    /** Upserts (or deletes, when nothing is left) one unlock row. */
    public void writeUnlock(UUID player, String unlock, boolean permanent, int credits) {
        db.execute(c -> {
            if (!permanent && credits <= 0) {
                try (PreparedStatement ps = c.prepareStatement("DELETE FROM unlocks WHERE player=? AND unlock=?")) {
                    ps.setString(1, player.toString());
                    ps.setString(2, unlock);
                    ps.executeUpdate();
                }
                return;
            }
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO unlocks(player,unlock,permanent,credits) VALUES (?,?,?,?) " +
                            "ON CONFLICT(player,unlock) DO UPDATE SET permanent=excluded.permanent, credits=excluded.credits")) {
                ps.setString(1, player.toString());
                ps.setString(2, unlock);
                ps.setInt(3, permanent ? 1 : 0);
                ps.setInt(4, Math.max(0, credits));
                ps.executeUpdate();
            }
        });
    }

    @Override
    public void close() {
        db.close();
    }
}
