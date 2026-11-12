package it.bamboo.core.compat;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.lang.reflect.Method;
import java.util.logging.Logger;

/**
 * Client protocol detection through ViaVersion (optional, via reflection).
 * <p>
 * The ViaVersion API object and method are resolved once. Trophies 2.0.1 resolved them on every call,
 * which meant thousands of reflective lookups per particle effect.
 */
public final class ClientVersion {

    private final Object viaApi;
    private final Method getPlayerVersion;

    public ClientVersion(Logger logger) {
        Object api = null;
        Method method = null;
        if (Bukkit.getPluginManager().getPlugin("ViaVersion") != null) {
            try {
                Class<?> via = Class.forName("com.viaversion.viaversion.api.Via");
                api = via.getMethod("getAPI").invoke(null);
                // Resolve through the public interface: the implementation class may not be public,
                // and invoking a method looked up on a non-public class throws IllegalAccessException.
                Class<?> apiInterface = Class.forName("com.viaversion.viaversion.api.ViaAPI");
                method = apiInterface.getMethod("getPlayerVersion", java.util.UUID.class);
                logger.info("ViaVersion detected: client-version checks enabled.");
            } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
                api = null;
                method = null;
                logger.warning("ViaVersion is installed but its API could not be used: " + e);
            }
        }
        this.viaApi = api;
        this.getPlayerVersion = method;
    }

    public boolean isViaAvailable() {
        return viaApi != null;
    }

    /** @return the player's protocol number, or the server's own protocol if unknown. */
    public int protocol(Player player) {
        if (viaApi != null) {
            try {
                Object result = getPlayerVersion.invoke(viaApi, player.getUniqueId());
                if (result instanceof Integer i && i > 0) return i;
            } catch (ReflectiveOperationException | RuntimeException ignored) {
                // fall through
            }
        }
        return ServerVersion.current().protocol();
    }
}
