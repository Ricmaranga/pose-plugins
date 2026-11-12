package it.bamboo.core.storage;

import it.bamboo.core.config.FileWatcher;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Single-threaded file writer.
 * <p>
 * Why single-threaded: writes to the same file stay in submission order, so an older snapshot can never
 * overwrite a newer one. Writes go to a temp file first and are then moved into place, so a crash mid-write
 * never leaves a half-written YAML file.
 */
public final class AsyncWriter {

    private final Logger logger;
    private final ExecutorService executor;

    public AsyncWriter(Logger logger, String threadName) {
        this.logger = logger;
        this.executor = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, threadName);
            t.setDaemon(true);
            return t;
        });
    }

    /** Queues a write of {@code content} to {@code file}. The content must already be a snapshot (a String). */
    public void write(File file, String content) {
        try {
            executor.execute(() -> writeNow(file, content, logger));
        } catch (RejectedExecutionException shuttingDown) {
            writeNow(file, content, logger); // during shutdown: write synchronously instead of losing data
        }
    }

    /** Writes synchronously on the calling thread (use on plugin disable). */
    public static void writeNow(File file, String content, Logger logger) {
        Path target = file.toPath();
        try {
            Path parent = target.getParent();
            if (parent != null) Files.createDirectories(parent);
            Path tmp = target.resolveSibling(target.getFileName() + ".tmp");
            byte[] bytes = content.getBytes(StandardCharsets.UTF_8);
            // Before the move: a watcher that sees the new content must already know it is the plugin's own save.
            FileWatcher.ownWrite(target, bytes);
            Files.write(tmp, bytes);
            try {
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            logger.log(Level.SEVERE, "Could not write " + file, e);
        }
    }

    /** Stops accepting work and waits for queued writes to finish. */
    public void shutdown(Duration timeout) {
        executor.shutdown();
        try {
            if (!executor.awaitTermination(timeout.toMillis(), TimeUnit.MILLISECONDS)) {
                logger.warning("File writer did not finish within " + timeout.toSeconds() + "s; some writes may be lost.");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
