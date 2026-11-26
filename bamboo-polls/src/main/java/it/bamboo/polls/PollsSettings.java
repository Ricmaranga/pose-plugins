package it.bamboo.polls;

import it.bamboo.core.util.SoundEffect;
import org.bukkit.configuration.ConfigurationSection;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Logger;

/** config.yml, read once per (re)load. Values out of range are logged and replaced. */
public final class PollsSettings {

    private final boolean autoReload;
    private final int showEndedDays;
    private final int maxOptions;
    private final long defaultDuration;
    private final boolean announceStart, announceEnd;
    private final int endingSoonMinutes;
    private final boolean remindOnJoin;
    private final int remindEveryMinutes;
    private final int joinDelaySeconds;
    private final boolean joinTitle;
    private final int joinList;
    private final boolean rewardsByDefault;
    private final String rewardCurrency;
    private final double rewardAmount;
    private final List<String> rewardCommands;
    private final Map<String, SoundEffect> sounds = new HashMap<>();

    private PollsSettings(ConfigurationSection c, Logger log) {
        autoReload = c.getBoolean("auto-reload", true);
        showEndedDays = clamp(log, "show-ended-days", c.getInt("show-ended-days", 7), 0, 3650);
        maxOptions = clamp(log, "max-options", c.getInt("max-options", 10), 2, 25);
        long d = TimeText.parse(c.getString("default-duration", "1d"));
        if (d < 0) log.warning("config.yml default-duration is not a duration (e.g. 1d, 12h, 2d 6h, none); using 1d.");
        defaultDuration = d < 0 ? 86_400_000L : d;
        announceStart = c.getBoolean("announce.start", true);
        announceEnd = c.getBoolean("announce.end", true);
        endingSoonMinutes = clamp(log, "announce.ending-soon-minutes", c.getInt("announce.ending-soon-minutes", 10), 0, 10_080);
        remindOnJoin = c.getBoolean("remind.on-join", true);
        remindEveryMinutes = clamp(log, "remind.every-minutes", c.getInt("remind.every-minutes", 30), 0, 10_080);
        joinDelaySeconds = clamp(log, "remind.join-delay-seconds", c.getInt("remind.join-delay-seconds", 3), 0, 60);
        joinTitle = c.getBoolean("remind.join-title", true);
        joinList = clamp(log, "remind.join-list", c.getInt("remind.join-list", 5), 1, 20);
        rewardsByDefault = c.getBoolean("rewards.default", false);
        rewardCurrency = c.getString("rewards.currency", "vault").trim().toLowerCase(Locale.ROOT);
        double amount = c.getDouble("rewards.amount", 0);
        if (!(amount >= 0) || !Double.isFinite(amount)) {
            log.warning("config.yml rewards.amount must be 0 or more; using 0.");
            amount = 0;
        }
        rewardAmount = amount;
        rewardCommands = List.copyOf(c.getStringList("rewards.commands"));
        ConfigurationSection snd = c.getConfigurationSection("sounds");
        if (snd != null) for (String k : snd.getKeys(false)) sounds.put(k, SoundEffect.parse(snd.getString(k, "")));
    }

    public static PollsSettings load(ConfigurationSection config, Logger log) {
        return new PollsSettings(config, log);
    }

    private static int clamp(Logger log, String path, int v, int min, int max) {
        if (v >= min && v <= max) return v;
        int fixed = Math.max(min, Math.min(max, v));
        log.warning("config.yml " + path + " = " + v + " is out of range (" + min + "-" + max + "); using " + fixed + ".");
        return fixed;
    }

    public boolean autoReload() {
        return autoReload;
    }

    /** Ended polls stay in everyone's list this many days. */
    public int showEndedDays() {
        return showEndedDays;
    }

    public int maxOptions() {
        return maxOptions;
    }

    /** Duration of a new poll, in ms (0 = until ended by hand). */
    public long defaultDuration() {
        return defaultDuration;
    }

    public boolean announceStart() {
        return announceStart;
    }

    public boolean announceEnd() {
        return announceEnd;
    }

    public int endingSoonMinutes() {
        return endingSoonMinutes;
    }

    public boolean remindOnJoin() {
        return remindOnJoin;
    }

    public int remindEveryMinutes() {
        return remindEveryMinutes;
    }

    /** Seconds after joining before the announcement, so it comes after the server's own join messages. */
    public int joinDelaySeconds() {
        return joinDelaySeconds;
    }

    /** Also a title on screen when joining with polls to vote in. */
    public boolean joinTitle() {
        return joinTitle;
    }

    /** Most polls listed in the join announcement (the rest: "and 3 more"). */
    public int joinList() {
        return joinList;
    }

    public boolean rewardsByDefault() {
        return rewardsByDefault;
    }

    public String rewardCurrency() {
        return rewardCurrency;
    }

    public double rewardAmount() {
        return rewardAmount;
    }

    public List<String> rewardCommands() {
        return rewardCommands;
    }

    public SoundEffect sound(String key) {
        return sounds.getOrDefault(key, SoundEffect.NONE);
    }
}
