package it.bamboo.core.config;

import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.logging.Level;

/**
 * Adds options that exist in the jar's default file but are missing from the server's copy.
 * <p>
 * Why: when a plugin update adds an option, admins keep their old file and never see the new key.
 * This merges the new keys in (with their comments) and never touches values the admin already set.
 * <p>
 * Map-like sections whose entries the admin is supposed to add or delete (shop entries, item currencies, ...)
 * must be listed in {@code ignoredPrefixes}; otherwise deleted defaults would come back on every restart.
 */
public final class ConfigUpdater {

    private ConfigUpdater() {
    }

    /**
     * @param resource        file name inside the jar and the data folder, e.g. {@code "config.yml"}
     * @param ignoredPrefixes paths whose children are never added back, e.g. {@code "currencies.items"}
     * @return true if the file was created or changed
     */
    public static boolean update(JavaPlugin plugin, String resource, String... ignoredPrefixes) {
        File file = new File(plugin.getDataFolder(), resource);
        if (!file.exists()) {
            if (plugin.getResource(resource) == null) return false;
            plugin.saveResource(resource, false);
            return true;
        }
        YamlConfiguration defaults;
        try (InputStream in = plugin.getResource(resource)) {
            if (in == null) return false;
            try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                defaults = YamlConfiguration.loadConfiguration(reader);
            }
        } catch (IOException e) {
            plugin.getLogger().log(Level.WARNING, "Could not read default " + resource, e);
            return false;
        }
        YamlConfiguration user = new YamlConfiguration();
        try {
            user.load(file);
        } catch (Exception e) {
            // A broken file must not be "repaired" by overwriting it: the admin would lose their edits.
            plugin.getLogger().log(Level.SEVERE, resource + " has a YAML error and was NOT updated. Fix it and reload.", e);
            return false;
        }

        int added = 0;
        for (String key : defaults.getKeys(true)) {
            if (isIgnored(key, ignoredPrefixes)) continue;
            if (user.contains(key, true)) continue;
            if (blockedByScalarParent(user, key)) continue;
            if (defaults.isConfigurationSection(key)) {
                user.createSection(key);
            } else {
                user.set(key, defaults.get(key));
            }
            user.setComments(key, defaults.getComments(key));
            user.setInlineComments(key, defaults.getInlineComments(key));
            if (!defaults.isConfigurationSection(key)) added++;
        }
        if (added == 0) return false;
        try {
            user.save(file);
            plugin.getLogger().info("Added " + added + " new option(s) to " + resource + ".");
            return true;
        } catch (IOException e) {
            plugin.getLogger().log(Level.WARNING, "Could not save updated " + resource, e);
            return false;
        }
    }

    private static boolean isIgnored(String key, String[] prefixes) {
        if (prefixes == null) return false;
        for (String p : prefixes) {
            if (p == null || p.isEmpty()) continue;
            // Children of an ignored section are skipped; the section itself is still created if missing.
            if (key.startsWith(p + ".")) return true;
        }
        return false;
    }

    /** True if some parent path of {@code key} is a plain value in the user file (setting it would wipe that value). */
    private static boolean blockedByScalarParent(YamlConfiguration user, String key) {
        int idx = key.indexOf('.');
        while (idx > 0) {
            String parent = key.substring(0, idx);
            if (user.contains(parent, true) && !user.isConfigurationSection(parent)) return true;
            idx = key.indexOf('.', idx + 1);
        }
        return false;
    }
}
