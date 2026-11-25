package it.bamboo.core.plugin;

import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Every Bamboo plugin keeps its files in {@code plugins/bbPlugins/<name>/} instead of a folder of its own directly in
 * {@code plugins/}.
 * <p>
 * Bukkit chooses a plugin's folder before the plugin's code runs and has no setting to change it, so each Bamboo plugin
 * points its own folder there from its constructor ({@link #relocate}), before anything reads or writes a file. Then
 * {@code getDataFolder()}, {@code getConfig()}, {@code saveConfig()} and {@code saveResource()} all use the new place,
 * also in plugin jars built for older bbCore versions. On the first start the folder from before is moved over. When
 * moving or pointing isn't possible, the plugin stays in its usual folder and the console says why: files are never
 * left behind or split between two places.
 * <p>
 * Code that looks for <em>other</em> plugins' folders must use {@link #serverPluginsFolder}, not
 * {@code getDataFolder().getParentFile()} (that is {@code plugins/bbPlugins} now).
 */
public final class PluginFolders {

    /** The folder inside the server's plugins folder that holds every Bamboo plugin's folder. */
    public static final String PARENT = "bbPlugins";

    /** Plugin name → the folder Bukkit gave it. */
    private static final Map<String, File> STANDARD = new ConcurrentHashMap<>();

    private PluginFolders() {
    }

    /** Moves {@code plugin}'s folder to {@code plugins/bbPlugins/<name>}. Call it from the plugin's constructor. */
    public static void relocate(JavaPlugin plugin) {
        File current = plugin.getDataFolder().getAbsoluteFile();
        File standard = STANDARD.computeIfAbsent(plugin.getName(), k -> current);
        File target = target(standard);
        if (target == null || current.equals(target)) return;
        Logger log = plugin.getLogger();
        Field dataFolder = field("dataFolder"), configFile = field("configFile");
        if (dataFolder == null || configFile == null) {
            log.warning("This server doesn't let " + plugin.getName() + " keep its files in plugins/" + PARENT
                    + "/, so it uses " + display(standard) + " as before.");
            return;
        }
        if (!prepare(standard, target, log)) return;
        try {
            dataFolder.set(plugin, target);
            configFile.set(plugin, new File(target, "config.yml"));
            Field cached = field("newConfig");
            if (cached != null) cached.set(plugin, null);
        } catch (IllegalAccessException | RuntimeException e) {
            log.log(Level.SEVERE, "Could not switch " + plugin.getName() + " to " + display(target) + ".", e);
            restore(plugin, dataFolder, standard, current, target, log);
        }
    }

    /**
     * Runs {@code action} while the plugin's folder is the one Bukkit gave it, for code that looks next to it for
     * server-wide files: bStats keeps its settings (and the admin's opt-out) in {@code plugins/bStats}. Skips
     * {@code action} if the folder can't be switched, rather than letting it find the wrong files.
     */
    public static void withStandardFolder(JavaPlugin plugin, Runnable action) {
        File standard = STANDARD.get(plugin.getName());
        File current = plugin.getDataFolder();
        if (standard == null || standard.equals(current.getAbsoluteFile())) {
            action.run();
            return;
        }
        Field dataFolder = field("dataFolder");
        if (dataFolder == null) return;
        try {
            dataFolder.set(plugin, standard);
        } catch (IllegalAccessException | RuntimeException e) {
            return;
        }
        try {
            action.run();
        } finally {
            try {
                dataFolder.set(plugin, current);
            } catch (IllegalAccessException e) {
                throw new IllegalStateException("Could not switch " + plugin.getName() + " back to its folder", e);
            }
        }
    }

    /** The server's plugins folder (the jars, other plugins' folders), wherever this plugin keeps its own files. */
    public static File serverPluginsFolder(Plugin plugin) {
        File standard = STANDARD.get(plugin.getName());
        File folder = standard != null ? standard : plugin.getDataFolder().getAbsoluteFile();
        File parent = folder.getParentFile();
        if (parent != null && PARENT.equalsIgnoreCase(parent.getName())) parent = parent.getParentFile();
        return parent;
    }

    // ------------------------------------------------------------------ the files

    /** {@code plugins/bbPlugins/<name>} for the folder Bukkit chose, or null if that is already inside bbPlugins. */
    static File target(File standard) {
        File plugins = standard.getAbsoluteFile().getParentFile();
        if (plugins == null || PARENT.equalsIgnoreCase(plugins.getName())) return null;
        return new File(new File(plugins, PARENT), standard.getName());
    }

    /**
     * Gets the plugin's files into {@code target}: moves {@code standard} there when only that one exists.
     *
     * @return true when the plugin should use {@code target}; false to stay in {@code standard}
     */
    static boolean prepare(File standard, File target, Logger log) {
        boolean before = standard.exists(), after = target.exists();
        if (before && after) {
            log.warning(display(standard) + " and " + display(target) + " both exist: using " + display(target) + ". "
                    + display(standard) + " is left as it is; delete it once you're sure nothing in it is needed.");
            return true;
        }
        if (!before) return true; // moved already, or a new install
        File parent = target.getParentFile();
        if (!parent.isDirectory() && !parent.mkdirs()) {
            log.warning("Could not create " + display(parent) + "; keeping " + display(standard) + " for now.");
            return false;
        }
        try {
            move(standard, target);
        } catch (IOException | RuntimeException e) {
            log.log(Level.WARNING, "Could not move " + display(standard) + " to " + display(target)
                    + ", so the plugin keeps the old folder for now. Stop the server and move it by hand.", e);
            return false;
        }
        log.info("Moved " + display(standard) + " to " + display(target) + ": every Bamboo plugin keeps its files in "
                + display(parent) + " now.");
        return true;
    }

    /** The folder couldn't be switched after the files were moved: put them back where the plugin will look. */
    private static void restore(JavaPlugin plugin, Field dataFolder, File standard, File current, File target, Logger log) {
        try {
            dataFolder.set(plugin, current);
        } catch (IllegalAccessException | RuntimeException ignored) {
            // nothing was changed
        }
        if (standard.exists() || !target.isDirectory()) return;
        try {
            move(target, standard);
            log.warning("Moved the files back to " + display(standard) + "; the plugin uses it as before.");
        } catch (IOException | RuntimeException e) {
            log.log(Level.SEVERE, "The files of " + plugin.getName() + " are in " + display(target) + ". Stop the server "
                    + "and move that folder back to " + display(standard) + ".", e);
        }
    }

    private static void move(File from, File to) throws IOException {
        try {
            Files.move(from.toPath(), to.toPath(), StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(from.toPath(), to.toPath());
        }
    }

    /** {@code plugins/bbCasino}, {@code plugins/bbPlugins/bbCasino}: short paths for the console. */
    static String display(File f) {
        File a = f.getAbsoluteFile(), parent = a.getParentFile();
        if (parent == null) return a.getPath();
        if (PARENT.equalsIgnoreCase(parent.getName()) && parent.getParentFile() != null) {
            return parent.getParentFile().getName() + "/" + parent.getName() + "/" + a.getName();
        }
        return parent.getName() + "/" + a.getName();
    }

    private static Field field(String name) {
        try {
            Field f = JavaPlugin.class.getDeclaredField(name);
            f.setAccessible(true);
            return f;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }
}
