package it.bamboo.spawners.model;

/** One-time per-spawner upgrades. The key is also the unlock id used by {@code /spawners unlock}. */
public enum Feature {
    VIRTUAL_STORAGE("virtual-storage", "Virtual storage"),
    CHEST_LINK("chest-link", "Chest link");

    private final String key;
    private final String displayName;

    Feature(String key, String displayName) {
        this.key = key;
        this.displayName = displayName;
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
