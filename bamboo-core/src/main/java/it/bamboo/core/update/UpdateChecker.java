package it.bamboo.core.update;

import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;

/**
 * SpigotMC update check (asynchronous).
 * <p>
 * Fixes over Trophies 2.0.1: 5-second connect/read timeouts (a dead API no longer pins a thread forever),
 * plain GET (no {@code setDoOutput}), and a numeric version compare so newer dev builds are not reported as outdated.
 */
public final class UpdateChecker {

    private UpdateChecker() {
    }

    public static void check(Plugin plugin, int resourceId) {
        if (resourceId <= 0) return;
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            HttpURLConnection conn = null;
            try {
                conn = (HttpURLConnection) URI.create("https://api.spigotmc.org/legacy/update.php?resource=" + resourceId).toURL().openConnection();
                conn.setRequestMethod("GET");
                conn.setConnectTimeout(5000);
                conn.setReadTimeout(5000);
                conn.setRequestProperty("User-Agent", plugin.getName() + "/" + plugin.getDescription().getVersion());
                String latest;
                try (BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                    latest = reader.readLine();
                }
                if (latest == null || latest.isBlank()) return;
                String current = plugin.getDescription().getVersion();
                int cmp = compare(latest.trim(), current);
                if (cmp > 0) {
                    plugin.getLogger().warning("A new version is available: " + latest.trim() + " (you run " + current + ").");
                } else {
                    plugin.getLogger().info("You are running the latest version.");
                }
            } catch (IOException | RuntimeException e) {
                plugin.getLogger().info("Could not check for updates: " + e.getMessage());
            } finally {
                if (conn != null) conn.disconnect();
            }
        });
    }

    /** @see Versions#compare(String, String) */
    public static int compare(String a, String b) {
        return Versions.compare(a, b);
    }
}
