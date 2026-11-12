package it.bamboo.core.text;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;

import java.lang.reflect.Method;

/**
 * Optional PlaceholderAPI support through reflection, so BambooCore has no compile-time dependency on it.
 * The method handle is resolved once and cached.
 */
public final class PapiHook {

    private static volatile boolean checked;
    private static Method setPlaceholders;

    private PapiHook() {
    }

    private static void init() {
        if (checked) return;
        synchronized (PapiHook.class) {
            if (checked) return;
            try {
                if (Bukkit.getPluginManager().getPlugin("PlaceholderAPI") != null) {
                    Class<?> api = Class.forName("me.clip.placeholderapi.PlaceholderAPI");
                    setPlaceholders = api.getMethod("setPlaceholders", OfflinePlayer.class, String.class);
                }
            } catch (ReflectiveOperationException | LinkageError e) {
                setPlaceholders = null;
            }
            checked = true;
        }
    }

    /** Re-detects PlaceholderAPI (e.g. after it was installed with a plugin manager). */
    public static void reset() {
        checked = false;
        setPlaceholders = null;
    }

    public static boolean isAvailable() {
        init();
        return setPlaceholders != null;
    }

    /** Applies PlaceholderAPI placeholders if available; otherwise returns the text unchanged. */
    public static String apply(OfflinePlayer player, String text) {
        if (player == null || text == null || text.indexOf('%') < 0) return text;
        init();
        Method m = setPlaceholders;
        if (m == null) return text;
        try {
            Object out = m.invoke(null, player, text);
            return out instanceof String s ? s : text;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return text;
        }
    }
}
