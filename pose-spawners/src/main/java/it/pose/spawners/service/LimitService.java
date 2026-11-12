package it.pose.spawners.service;

import it.pose.spawners.PoseSpawners;
import it.pose.spawners.config.SpawnersSettings;
import org.bukkit.entity.Player;
import org.bukkit.permissions.PermissionAttachmentInfo;

/**
 * Per-player spawner limits: {@code limits.default} from config, raised by {@code posespawners.limit.<n>}
 * (the highest wins) or removed by {@code posespawners.limit.unlimited}.
 */
public final class LimitService {

    private static final String PREFIX = "posespawners.limit.";

    private final PoseSpawners plugin;

    public LimitService(PoseSpawners plugin) {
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
                // e.g. posespawners.limit.check: not a number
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

    /** Max stack size for this player: config value, raised by {@code posespawners.stack.<n>}. */
    public int maxStack(Player player) {
        int best = plugin.settings().maxStack;
        for (PermissionAttachmentInfo info : player.getEffectivePermissions()) {
            if (!info.getValue()) continue;
            String perm = info.getPermission();
            if (!perm.startsWith("posespawners.stack.")) continue;
            try {
                best = Math.max(best, Integer.parseInt(perm.substring("posespawners.stack.".length())));
            } catch (NumberFormatException ignored) {
                // not a number
            }
        }
        return best;
    }
}
