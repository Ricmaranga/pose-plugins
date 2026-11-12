package it.bamboo.core.storage;

import org.bukkit.plugin.Plugin;

import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * SQLite database with all access confined to one background thread.
 * <p>
 * Why one thread: a SQLite connection must not be used concurrently, and a single writer keeps statements in
 * order (no lost updates) without any locking in plugin code. WAL mode keeps writes fast.
 * The SQLite JDBC driver ships with Spigot and Paper, so nothing is shaded.
 * <p>
 * Never call {@link #sync} from inside a task already running on the database thread (it would deadlock).
 */
public final class SqlDatabase implements AutoCloseable {

    @FunctionalInterface
    public interface SqlFunction<T> {
        T apply(Connection connection) throws SQLException;
    }

    @FunctionalInterface
    public interface SqlAction {
        void run(Connection connection) throws SQLException;
    }

    private final Logger logger;
    private final String url;
    private final ExecutorService executor;
    private Connection connection; // only touched on the executor thread

    public SqlDatabase(Plugin plugin, File file) throws SQLException {
        this.logger = plugin.getLogger();
        File parent = file.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            throw new SQLException("Could not create folder " + parent);
        }
        try {
            Class.forName("org.sqlite.JDBC");
        } catch (ClassNotFoundException e) {
            throw new SQLException("SQLite driver not found. It ships with Spigot/Paper; is this a custom server jar?", e);
        }
        this.url = "jdbc:sqlite:" + file.getAbsolutePath();
        this.executor = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, plugin.getName() + "-db");
            t.setDaemon(true);
            return t;
        });
        sync(c -> null); // open eagerly so configuration errors show up at startup
    }

    private Connection connection() throws SQLException {
        if (connection == null || connection.isClosed()) {
            connection = DriverManager.getConnection(url);
            try (Statement s = connection.createStatement()) {
                s.execute("PRAGMA journal_mode=WAL");
                s.execute("PRAGMA synchronous=NORMAL");
                s.execute("PRAGMA foreign_keys=ON");
                s.execute("PRAGMA busy_timeout=5000");
            }
        }
        return connection;
    }

    /** Runs on the database thread; the future completes with the result or the SQLException. */
    public <T> CompletableFuture<T> async(SqlFunction<T> fn) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                return fn.apply(connection());
            } catch (SQLException e) {
                throw new CompletionException(e);
            }
        }, executor);
    }

    /** Fire-and-forget write; errors are logged. */
    public void execute(SqlAction action) {
        async(c -> {
            action.run(c);
            return null;
        }).exceptionally(t -> {
            logger.log(Level.SEVERE, "Database write failed", t instanceof CompletionException ce && ce.getCause() != null ? ce.getCause() : t);
            return null;
        });
    }

    /** Runs on the database thread and waits for the result (startup / shutdown only). */
    public <T> T sync(SqlFunction<T> fn) throws SQLException {
        try {
            return async(fn).get(60, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new SQLException("Interrupted while waiting for the database", e);
        } catch (ExecutionException e) {
            Throwable cause = e.getCause() instanceof CompletionException ce && ce.getCause() != null ? ce.getCause() : e.getCause();
            if (cause instanceof SQLException se) throw se;
            throw new SQLException(cause);
        } catch (TimeoutException e) {
            throw new SQLException("Database did not answer within 60 seconds", e);
        }
    }

    /** Runs a block inside a transaction (commit on success, rollback on error). Call from inside a database task. */
    public static void transaction(Connection c, SqlAction body) throws SQLException {
        boolean auto = c.getAutoCommit();
        c.setAutoCommit(false);
        try {
            body.run(c);
            c.commit();
        } catch (SQLException | RuntimeException e) {
            c.rollback();
            throw e;
        } finally {
            c.setAutoCommit(auto);
        }
    }

    /** Waits for queued work, then closes the connection. */
    @Override
    public void close() {
        try {
            executor.submit(() -> {
                try {
                    if (connection != null && !connection.isClosed()) connection.close();
                } catch (SQLException e) {
                    logger.log(Level.WARNING, "Error closing database", e);
                }
            });
        } catch (java.util.concurrent.RejectedExecutionException ignored) {
            // already shut down
        }
        executor.shutdown();
        try {
            if (!executor.awaitTermination(30, TimeUnit.SECONDS)) {
                logger.warning("Database thread did not stop within 30s.");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
