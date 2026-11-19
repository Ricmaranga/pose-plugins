package it.bamboo.casino;

import java.util.Locale;

/** Every game type. Slot machines are one game with several machines (slots.yml). */
public enum Game {
    BLACKJACK,
    ROULETTE,
    SLOTS,
    BACCARAT,
    CRASH,
    WHEEL,
    PLINKO,
    COINFLIP;

    /** Lower-case id used in configs, commands and permissions. */
    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public String permission() {
        return "bbcasino.play." + id();
    }

    /** @return the game for an id, or null. */
    public static Game parse(String id) {
        if (id == null) return null;
        for (Game g : values()) if (g.id().equalsIgnoreCase(id.trim())) return g;
        return null;
    }
}
