package it.bamboo.battlepass.config;

import it.bamboo.battlepass.util.Dates;
import it.bamboo.core.util.SoundEffect;
import org.bukkit.configuration.file.FileConfiguration;

import java.time.ZoneId;

/** {@code config.yml}, parsed once per (re)load so menus and listeners never re-read the file. */
public final class BattlepassSettings {

    private final boolean autoReload;
    private final ZoneId zone;
    private final boolean claimsAfterEnd;

    private final boolean playtimeEnabled;
    private final long playtimeXp;
    private final int playtimeMinutes;
    private final boolean playtimeRequireMovement;

    private final SoundEffect levelUpSound;
    private final boolean levelUpTitle;
    private final boolean joinReminder;

    private BattlepassSettings(FileConfiguration c) {
        autoReload = c.getBoolean("auto-reload", true);
        zone = Dates.zone(c.getString("timezone", ""));
        claimsAfterEnd = c.getBoolean("claims-after-end", true);

        playtimeEnabled = c.getBoolean("playtime-xp.enabled", true);
        playtimeXp = Math.max(0, c.getLong("playtime-xp.amount", 50));
        playtimeMinutes = Math.max(1, c.getInt("playtime-xp.every-minutes", 5));
        playtimeRequireMovement = c.getBoolean("playtime-xp.require-movement", true);

        levelUpSound = SoundEffect.parse(c.getString("level-up.sound", "entity.player.levelup"));
        levelUpTitle = c.getBoolean("level-up.title", true);
        joinReminder = c.getBoolean("join-reminder", true);
    }

    public static BattlepassSettings load(FileConfiguration config) {
        return new BattlepassSettings(config);
    }

    public boolean autoReload() {
        return autoReload;
    }

    /** Zone that pass dates in passes.yml are written in. */
    public ZoneId zone() {
        return zone;
    }

    public boolean claimsAfterEnd() {
        return claimsAfterEnd;
    }

    public boolean playtimeEnabled() {
        return playtimeEnabled && playtimeXp > 0;
    }

    public long playtimeXp() {
        return playtimeXp;
    }

    public int playtimeMinutes() {
        return playtimeMinutes;
    }

    public boolean playtimeRequireMovement() {
        return playtimeRequireMovement;
    }

    /** {@code level-up.sound}: {@code "key [volume] [pitch]"}, "" for none. */
    public SoundEffect levelUpSound() {
        return levelUpSound;
    }

    public boolean levelUpTitle() {
        return levelUpTitle;
    }

    public boolean joinReminder() {
        return joinReminder;
    }
}
