package it.bamboo.battlepass.model;

import it.bamboo.core.economy.Price;

import java.time.Duration;
import java.time.Instant;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;
import java.util.regex.Pattern;

/**
 * One battle pass (a "season"): its levels, XP curve, time window, premium access and rewards.
 * Mutable, like bbTrophies' {@code Trophy}: the editor changes it in place and then asks the store to save.
 */
public final class Pass {

    public static final int MAX_LEVELS = 1000;
    public static final Pattern ID = Pattern.compile("[a-z0-9_-]{1,32}");

    public enum Status {
        /** {@code enabled: false}: hidden from players, no XP, no claims. */
        DISABLED,
        /** Before {@code start}. */
        UPCOMING,
        ACTIVE,
        /** After {@code end}: no more XP; claims depend on {@code claims-after-end}. */
        ENDED
    }

    private final String id;
    private String name;
    private boolean enabled;
    private Instant start;
    private Instant end;
    private int levels;
    private XpCurve curve;
    private String premiumPermission;
    private Price premiumPrice = Price.FREE;
    private final Map<Lane, NavigableMap<Integer, Reward>> rewards = new EnumMap<>(Lane.class);

    public Pass(String id) {
        this.id = id;
        this.name = id;
        this.levels = 30;
        this.curve = new XpCurve(1000, 0);
        for (Lane lane : Lane.values()) rewards.put(lane, new TreeMap<>());
    }

    /** A new pass from the editor: disabled, so it never goes live half-built. */
    public static Pass createDefault(String id) {
        Pass p = new Pass(id);
        p.setName("&6&l" + id);
        p.setEnabled(false);
        return p;
    }

    public static boolean isValidId(String id) {
        return id != null && ID.matcher(id).matches();
    }

    // ------------------------------------------------------------------ time window

    public Status status(Instant now) {
        if (!enabled) return Status.DISABLED;
        if (start != null && now.isBefore(start)) return Status.UPCOMING;
        if (end != null && !now.isBefore(end)) return Status.ENDED;
        return Status.ACTIVE;
    }

    /** Time until the pass ends, or null when it has no end. */
    public Duration timeLeft(Instant now) {
        if (end == null) return null;
        Duration d = Duration.between(now, end);
        return d.isNegative() ? Duration.ZERO : d;
    }

    // ------------------------------------------------------------------ rewards

    /** The reward at this level and lane, or null if nothing is set. */
    public Reward reward(int level, Lane lane) {
        return rewards.get(lane).get(level);
    }

    /** The reward at this level and lane, created empty if missing (for the editor). */
    public Reward rewardOrCreate(int level, Lane lane) {
        return rewards.get(lane).computeIfAbsent(level, l -> new Reward());
    }

    public void setReward(int level, Lane lane, Reward reward) {
        if (reward == null) rewards.get(lane).remove(level);
        else rewards.get(lane).put(level, reward);
    }

    /** Every reward of a lane by level, including levels above {@link #levels()} (kept, but never shown). */
    public NavigableMap<Integer, Reward> rewards(Lane lane) {
        return Collections.unmodifiableNavigableMap(rewards.get(lane));
    }

    // ------------------------------------------------------------------ properties

    public String id() {
        return id;
    }

    public String name() {
        return name;
    }

    public void setName(String name) {
        this.name = name == null || name.isBlank() ? id : name;
    }

    public boolean enabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public Instant start() {
        return start;
    }

    public void setStart(Instant start) {
        this.start = start;
    }

    public Instant end() {
        return end;
    }

    public void setEnd(Instant end) {
        this.end = end;
    }

    public int levels() {
        return levels;
    }

    public void setLevels(int levels) {
        this.levels = Math.max(1, Math.min(MAX_LEVELS, levels));
    }

    public XpCurve curve() {
        return curve;
    }

    public void setCurve(XpCurve curve) {
        this.curve = curve == null ? new XpCurve(1000, 0) : curve;
    }

    /** The permission that grants premium: the configured one, or {@code bbbattlepass.premium.<id>}. */
    public String premiumPermission() {
        return premiumPermission == null ? "bbbattlepass.premium." + id : premiumPermission;
    }

    /** Null when the default permission is used. */
    public String customPremiumPermission() {
        return premiumPermission;
    }

    public void setPremiumPermission(String permission) {
        this.premiumPermission = permission == null || permission.isBlank() ? null : permission.trim();
    }

    /** Price to buy premium in game; {@link Price#FREE} means it can't be bought, only granted. */
    public Price premiumPrice() {
        return premiumPrice;
    }

    public void setPremiumPrice(Price price) {
        this.premiumPrice = price == null ? Price.FREE : price;
    }
}
