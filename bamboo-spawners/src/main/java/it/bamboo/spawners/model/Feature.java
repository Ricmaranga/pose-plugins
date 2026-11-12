package it.bamboo.spawners.model;

/** One-time per-spawner upgrades. The key is also the unlock id used by {@code /spawners unlock}. */
public enum Feature {
    VIRTUAL_STORAGE("virtual-storage", "Virtual storage", false),
    CHEST_LINK("chest-link", "Chest link", false),
    /** Choose which drops a virtual spawner keeps. Free for everyone unless upgrades.yml says otherwise. */
    FILTER("filter", "Loot filter", true);

    private final String key;
    private final String displayName;
    private final boolean openByDefault;

    Feature(String key, String displayName, boolean openByDefault) {
        this.key = key;
        this.displayName = displayName;
        this.openByDefault = openByDefault;
    }

    /** Rule used when upgrades.yml has no section for this feature (e.g. a file from before it existed). */
    public AccessRule defaultRule() {
        return openByDefault ? AccessRule.OPEN
                : new AccessRule(true, Availability.LOCKED, "", UnlockScope.PLAYER, it.bamboo.core.economy.Price.FREE);
    }

    /** Features that only make sense with virtual storage. */
    public boolean requiresVirtual() {
        return this != VIRTUAL_STORAGE;
    }

    public String key() {
        return key;
    }

    public String displayName() {
        return displayName;
    }

    public static Feature byKey(String key) {
        for (Feature f : values()) if (f.key.equalsIgnoreCase(key)) return f;
        return null;
    }
}
