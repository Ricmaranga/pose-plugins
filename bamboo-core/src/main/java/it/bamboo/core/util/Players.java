package it.bamboo.core.util;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/** Player helpers: inventory space checks, give-or-drop, safe offline lookups. */
public final class Players {

    private Players() {
    }

    /**
     * How many of {@code item} fit in the player's main inventory (36 slots, no armour/off-hand),
     * counting empty slots and partially filled stacks of a similar item.
     */
    public static int spaceFor(Player player, ItemStack item) {
        if (item == null || item.getType().isAir()) return 0;
        int max = item.getMaxStackSize();
        int space = 0;
        for (ItemStack slot : player.getInventory().getStorageContents()) {
            if (slot == null || slot.getType().isAir()) {
                space += max;
            } else if (slot.isSimilar(item)) {
                space += Math.max(0, max - slot.getAmount());
            }
        }
        return space;
    }

    /**
     * Gives {@code amount} copies of {@code template} split into valid stacks.
     * Anything that does not fit is dropped at the player's feet.
     *
     * @return the number of items dropped on the ground (0 if everything fit).
     */
    public static int giveOrDrop(Player player, ItemStack template, int amount) {
        if (amount <= 0) return 0;
        PlayerInventory inv = player.getInventory();
        int max = template.getMaxStackSize();
        int dropped = 0;
        int left = amount;
        while (left > 0) {
            int n = Math.min(max, left);
            ItemStack stack = template.clone();
            stack.setAmount(n);
            Map<Integer, ItemStack> overflow = inv.addItem(stack);
            for (ItemStack rest : overflow.values()) {
                dropped += rest.getAmount();
                Location loc = player.getLocation();
                if (loc.getWorld() != null) loc.getWorld().dropItemNaturally(loc, rest);
            }
            left -= n;
        }
        return dropped;
    }

    /** @return the online player with exactly this name (case-insensitive), or null. */
    public static Player online(String name) {
        return name == null ? null : Bukkit.getPlayerExact(name);
    }

    /** Names of the online players, for tab completion. */
    public static List<String> onlineNames() {
        List<String> names = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) names.add(p.getName());
        return names;
    }

    /** True for a player who is online or has played on this server before. */
    public static boolean isKnown(OfflinePlayer player) {
        return player != null && (player.isOnline() || player.hasPlayedBefore());
    }

    /**
     * Resolves a player by name or UUID without blocking the main thread.
     * <ul>
     *     <li>UUID text or online player: answered immediately.</li>
     *     <li>Name of an offline player: looked up asynchronously (this may hit Mojang's API),
     *     then the callback runs back on the main thread.</li>
     * </ul>
     * The callback receives {@code null} if the input is blank.
     */
    public static void resolveAsync(Plugin plugin, String nameOrUuid, Consumer<OfflinePlayer> callback) {
        if (nameOrUuid == null || nameOrUuid.isBlank()) {
            callback.accept(null);
            return;
        }
        Player online = Bukkit.getPlayerExact(nameOrUuid);
        if (online != null) {
            callback.accept(online);
            return;
        }
        try {
            UUID uuid = UUID.fromString(nameOrUuid);
            callback.accept(Bukkit.getOfflinePlayer(uuid));
            return;
        } catch (IllegalArgumentException ignored) {
            // not a UUID: fall through to a name lookup
        }
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            @SuppressWarnings("deprecation") // name lookups are deprecated because names change; we only use the UUID.
            OfflinePlayer result = Bukkit.getOfflinePlayer(nameOrUuid);
            if (!plugin.isEnabled()) return;
            Bukkit.getScheduler().runTask(plugin, () -> callback.accept(result));
        });
    }
}
