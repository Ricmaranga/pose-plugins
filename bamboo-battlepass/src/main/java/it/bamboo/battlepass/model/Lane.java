package it.bamboo.battlepass.model;

import java.util.Locale;

/** The two reward rows of a pass. */
public enum Lane {
    FREE,
    PREMIUM;

    /** Lower-case name used in files and commands. */
    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static Lane parse(String text) {
        if (text == null) return null;
        for (Lane l : values()) if (l.key().equalsIgnoreCase(text.trim())) return l;
        return null;
    }
}
