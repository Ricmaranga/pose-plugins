package it.bamboo.spawners.service;

import it.bamboo.spawners.BambooSpawners;
import it.bamboo.spawners.config.SpawnersSettings;
import org.bukkit.entity.Player;
import org.bukkit.permissions.PermissionAttachmentInfo;

/**
 * Per-player spawner limits: {@code limits.default} from config, raised by {@code bbspawners.limit.<n>}
 * (the highest wins) or removed by {@code bbspawners.limit.unlimited}.
 */
public final class LimitService {

    private static final String PREFIX = "bbspawners.limit.";

    private final BambooSpawners plugin;

    public LimitService(BambooSpawners plugin) {
        this.plugin = plugin;
    }

    public int limit(Player player) {
        SpawnersSettings s = plugin.settings();
        if (!s.limitsEnabled || player.hasPermission(PREFIX + "unlimited")) return Integer.MAX_VALUE;
        int best = s.defaultLimit;
        for (PermissionAttachmentInfo info : player.getEffectivePermissions()) {
            if (!info.getValue()) continue;
            String perm = info.getPermission();
            if (!perm.startsWith(PREFIX)) continue;
            try {
                best = Math.max(best, Integer.parseInt(perm.substring(PREFIX.length())));
            } catch (NumberFormatException ignored) {
                // e.g. bbspawners.limit.check: not a number
            }
        }
        return best;
    }

    public int count(Player player) {
        return plugin.registry().countOwned(player.getUniqueId(), plugin.settings().countStacked);
    }

    /**
     * @param newSpawners how many spawners the action adds to the player's count
     *                    (for stacking: the amount if stacks count, else 0)
     */
    public boolean canAdd(Player player, int newSpawners) {
        if (newSpawners <= 0) return true;
        int limit = limit(player);
        if (limit == Integer.MAX_VALUE) return true;
        return (long) count(player) + newSpawners <= limit;
    }

    /** Max stack size for this player: config value, raised by {@code bbspawners.stack.<n>}. */
    public int maxStack(Player player) {
        int best = plugin.settings().maxStack;
        for (PermissionAttachmentInfo info : player.getEffectivePermissions()) {
            if (!info.getValue()) continue;
            String perm = info.getPermission();
            if (!perm.startsWith("bbspawners.stack.")) continue;
            try {
                best = Math.max(best, Integer.parseInt(perm.substring("bbspawners.stack.".length())));
            } catch (NumberFormatException ignored) {
                // not a number
            }
        }
        return best;
    }
}
