package it.bamboo.spawners.model;

import java.util.Locale;

/**
 * Unlock ids used by {@code /spawners unlock <player> <id>} and the permission {@code bbspawners.unlock.<id>}.
 * <ul>
 *     <li>{@code level-<n>}: reaching level n (on any level track)</li>
 *     <li>{@code virtual-storage}, {@code chest-link}, {@code filter}: the features</li>
 *     <li>{@code storage-<n>}: storage upgrade tier n</li>
 *     <li>{@code shop-<entry>}: buying a shop entry</li>
 * </ul>
 */
public final class UnlockIds {

    private UnlockIds() {
    }

    public static String level(int level) {
        return "level-" + level;
    }

    public static String feature(Feature feature) {
        return feature.key();
    }

    public static String storage(int tier) {
        return "storage-" + tier;
    }

    public static String shop(String entryId) {
        return "shop-" + entryId.toLowerCase(Locale.ROOT);
    }

    public static String normalize(String id) {
        return id == null ? "" : id.trim().toLowerCase(Locale.ROOT);
    }
}
