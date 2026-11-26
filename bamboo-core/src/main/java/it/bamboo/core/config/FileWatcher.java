package it.bamboo.core.config;

import org.bukkit.Bukkit;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryIteratorException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reloads a plugin when an admin edits one of the {@code .yml} files in its data folder.
 * <ul>
 *     <li>The plugin's own saves are ignored: {@link it.bamboo.core.storage.AsyncWriter} reports what it writes through
 *     {@link #ownWrite}, and a file whose content matches the last own write is not an edit.</li>
 *     <li>An edit must stay unchanged for one extra check before it is loaded, so a file that is still being written
 *     (editor saving in steps, FTP upload) is never read half-finished.</li>
 *     <li>If an edited file has a YAML error, nothing is reloaded and the previous version stays in use;
 *     the next save of that file tries again.</li>
 *     <li>Files are read on an async thread; every decision and the reload itself run on the main thread.</li>
 * </ul>
 */
public final class FileWatcher {

    private static final Map<Path, String> OWN_WRITES = new ConcurrentHashMap<>();
    private static final Pattern POSITION = Pattern.compile("line (\\d+), column (\\d+)");

    private final Plugin plugin;
    private final Path folder;
    private final Consumer<List<String>> reload;
    private final BiConsumer<String, String> invalid;
    private final AtomicBoolean reading = new AtomicBoolean();
    private Map<String, String> baseline = Map.of();
    private Map<String, String> pending;
    private BukkitTask task;

    /**
     * @param reload  main thread, with the edited file names (sorted); must reload the plugin's files
     * @param invalid main thread, with a file name and a short description of its YAML error (already logged)
     */
    public FileWatcher(Plugin plugin, Consumer<List<String>> reload, BiConsumer<String, String> invalid) {
        this.plugin = plugin;
        this.folder = plugin.getDataFolder().toPath();
        this.reload = reload;
        this.invalid = invalid;
    }

    /** Called by the file writer right before it replaces a file, so that content is never taken for an admin edit. */
    public static void ownWrite(Path file, byte[] content) {
        OWN_WRITES.put(key(file), digest(content));
    }

    /** Starts or stops checking. Starting takes the files as they are now as the baseline. Main thread. */
    public void setEnabled(boolean enabled, long periodTicks) {
        if (enabled == (task != null)) return;
        if (!enabled) {
            task.cancel();
            task = null;
            pending = null;
            return;
        }
        rebaseline();
        long period = Math.max(1, periodTicks);
        task = Bukkit.getScheduler().runTaskTimerAsynchronously(plugin, this::read, period, period);
    }

    /** Accepts the files as they are now as loaded (call after any manual reload). Main thread. */
    public void rebaseline() {
        baseline = digests(folder);
        pending = null;
    }

    private void read() {
        if (!reading.compareAndSet(false, true)) return;
        Map<String, String> now;
        try {
            now = digests(folder);
        } catch (RuntimeException e) {
            reading.set(false); // never leave the flag set, or checking would stop for good
            return;
        }
        if (!plugin.isEnabled()) return;
        Bukkit.getScheduler().runTask(plugin, () -> {
            reading.set(false);
            evaluate(now);
        });
    }

    private void evaluate(Map<String, String> now) {
        if (task == null) return;
        Set<String> names = new TreeSet<>(baseline.keySet());
        names.addAll(now.keySet());
        Map<String, String> accepted = new HashMap<>(baseline);
        Map<String, String> edits = new HashMap<>();
        for (String name : names) {
            String digest = now.get(name); // null = deleted
            if (Objects.equals(digest, baseline.get(name))) continue;
            if (digest != null && digest.equals(OWN_WRITES.get(key(folder.resolve(name))))) {
                accepted.put(name, digest);
                continue;
            }
            edits.put(name, digest);
        }
        baseline = accepted;
        if (edits.isEmpty()) {
            pending = null;
            return;
        }
        if (!edits.equals(pending)) {
            pending = edits; // wait one more check: the file may still be being written
            return;
        }
        pending = null;
        List<String> edited = new ArrayList<>(edits.keySet());
        Collections.sort(edited);

        boolean broken = false;
        for (String name : edited) {
            String error = yamlError(folder.resolve(name));
            if (error == null) continue;
            broken = true;
            plugin.getLogger().warning(name + " was edited but has a YAML error (" + error + "). Nothing was reloaded; "
                    + "the previous version stays in use until the file is fixed.");
            invalid.accept(name, error);
        }
        if (broken) {
            baseline = now; // don't repeat the warning every check; the next save retries
            return;
        }
        try {
            reload.accept(edited);
        } catch (RuntimeException e) {
            plugin.getLogger().log(Level.SEVERE, "Automatic reload failed", e);
        }
        rebaseline(); // the reload may have added new default options to the files
    }

    /**
     * The {@code .yml} files directly in {@code folder} (the ones a plugin reloads; subfolders hold data) that have a
     * YAML error, by name, with a one-line description such as {@code "line 5: mapping values are not allowed here"}.
     */
    public static Map<String, String> yamlErrors(Path folder) {
        Map<String, String> out = new java.util.TreeMap<>();
        if (!Files.isDirectory(folder)) return out;
        try (DirectoryStream<Path> files = Files.newDirectoryStream(folder, "*.yml")) {
            for (Path f : files) {
                String error = yamlError(f);
                if (error != null) out.put(f.getFileName().toString(), error);
            }
        } catch (IOException | DirectoryIteratorException ignored) {
            // An unreadable folder: nothing to report here, the reload itself will say what fails.
        }
        return out;
    }

    /** Null when the file is fine or no longer exists, otherwise a one-line description of the error. */
    private static String yamlError(Path file) {
        if (!Files.isRegularFile(file)) return null;
        try {
            new YamlConfiguration().loadFromString(new String(Files.readAllBytes(file), StandardCharsets.UTF_8));
            return null;
        } catch (InvalidConfigurationException e) {
            return shortError(e.getMessage());
        } catch (IOException e) {
            return "could not read the file: " + e.getMessage();
        }
    }

    /** "line 5: mapping values are not allowed here" out of SnakeYAML's multi-line message. */
    static String shortError(String message) {
        if (message == null || message.isBlank()) return "invalid YAML";
        String[] lines = message.split("\\R");
        for (int i = lines.length - 1; i >= 0; i--) {
            Matcher m = POSITION.matcher(lines[i]);
            if (!m.find()) continue;
            // SnakeYAML puts the problem on the line just above its position.
            String what = i > 0 ? stripExceptionName(lines[i - 1].trim()) : "";
            return "line " + m.group(1) + (what.isEmpty() ? "" : ": " + what);
        }
        return stripExceptionName(lines[0].trim());
    }

    private static String stripExceptionName(String line) {
        return line.replaceFirst("^[\\w.$]+(Exception|Error):\\s*", "");
    }

    private static Map<String, String> digests(Path folder) {
        Map<String, String> out = new HashMap<>();
        if (!Files.isDirectory(folder)) return out;
        try (DirectoryStream<Path> files = Files.newDirectoryStream(folder, "*.yml")) {
            for (Path f : files) {
                if (!Files.isRegularFile(f)) continue;
                try {
                    out.put(f.getFileName().toString(), digest(Files.readAllBytes(f)));
                } catch (IOException ignored) {
                    // Being replaced right now: it shows up as changed and settles on the next check.
                }
            }
        } catch (IOException | DirectoryIteratorException ignored) {
            // Folder unreadable this time; try again on the next check.
        }
        return out;
    }

    private static Path key(Path file) {
        return file.toAbsolutePath().normalize();
    }

    private static String digest(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is always available", e);
        }
    }
}
