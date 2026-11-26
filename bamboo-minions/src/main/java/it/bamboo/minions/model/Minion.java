package it.bamboo.minions.model;

import it.bamboo.core.util.BlockPos;

import java.util.UUID;

/**
 * One placed minion. Plain data: what it is, where, what it holds and how far it is into its next harvest.
 * Main thread only.
 */
public final class Minion {

    private final UUID id;
    private final UUID owner;
    private final String type;
    private final BlockPos pos;
    private final long placed;
    private final Storage storage;
    private String ownerName;
    private int tier;
    private long lastWorked;
    /** Part of the next harvest already done (0..1). */
    private double progress;
    /** Usable spots in its field the last time it was looked at; -1 = never looked at. */
    private int spots = -1;
    private int fuelBonus;
    private long fuelUntil;
    private boolean autoSell;
    private boolean autoSellOn;
    /** Auto-sell money not paid to the owner yet. */
    private double earnings;
    private long harvests;
    private boolean dirty;

    public Minion(UUID id, UUID owner, String ownerName, String type, int tier, BlockPos pos, long placed, Storage storage) {
        this.id = id;
        this.owner = owner;
        this.ownerName = ownerName == null ? "" : ownerName;
        this.type = type;
        this.tier = Math.max(1, tier);
        this.pos = pos;
        this.placed = placed;
        this.storage = storage == null ? new Storage() : storage;
        this.lastWorked = placed;
    }

    public UUID id() {
        return id;
    }

    public UUID owner() {
        return owner;
    }

    public String ownerName() {
        return ownerName;
    }

    public void ownerName(String name) {
        if (name != null && !name.equals(ownerName)) {
            ownerName = name;
            dirty = true;
        }
    }

    public String type() {
        return type;
    }

    public BlockPos pos() {
        return pos;
    }

    public long placed() {
        return placed;
    }

    public Storage storage() {
        return storage;
    }

    public int tier() {
        return tier;
    }

    public void tier(int tier) {
        this.tier = Math.max(1, tier);
        dirty = true;
    }

    public long lastWorked() {
        return lastWorked;
    }

    public void lastWorked(long time) {
        lastWorked = time;
    }

    public double progress() {
        return progress;
    }

    public void progress(double p) {
        progress = Double.isFinite(p) ? Math.max(0, Math.min(1, p)) : 0;
    }

    public int spots() {
        return spots;
    }

    public void spots(int n) {
        if (n != spots) {
            spots = n;
            dirty = true;
        }
    }

    public int fuelBonus() {
        return fuelBonus;
    }

    public long fuelUntil() {
        return fuelUntil;
    }

    /** Fertilizer: {@code bonus}% faster until {@code until} (epoch millis). */
    public void fuel(int bonus, long until) {
        fuelBonus = Math.max(0, bonus);
        fuelUntil = until;
        dirty = true;
    }

    /** The fertilizer bonus working at {@code now} (0 when there is none or it ran out). */
    public int fuelBonusAt(long now) {
        return fuelBonus > 0 && fuelUntil > now ? fuelBonus : 0;
    }

    public boolean autoSell() {
        return autoSell;
    }

    public boolean autoSellOn() {
        return autoSell && autoSellOn;
    }

    public void autoSell(boolean unlocked, boolean on) {
        autoSell = unlocked;
        autoSellOn = on;
        dirty = true;
    }

    public double earnings() {
        return earnings;
    }

    public void addEarnings(double amount) {
        if (amount > 0 && Double.isFinite(amount)) {
            earnings += amount;
            dirty = true;
        }
    }

    /** @return the unpaid money, now cleared */
    public double takeEarnings() {
        double e = earnings;
        earnings = 0;
        if (e > 0) dirty = true;
        return e;
    }

    public long harvests() {
        return harvests;
    }

    public void addHarvests(long n) {
        if (n > 0) {
            harvests += n;
            dirty = true;
        }
    }

    public boolean isDirty() {
        return dirty;
    }

    public void markDirty() {
        dirty = true;
    }

    public void clean() {
        dirty = false;
    }

    /** Restores the fields saved in the database (loading only). */
    public void load(long lastWorked, double progress, int spots, int fuelBonus, long fuelUntil, boolean autoSell,
                     boolean autoSellOn, double earnings, long harvests) {
        this.lastWorked = lastWorked;
        progress(progress);
        this.spots = spots;
        this.fuelBonus = Math.max(0, fuelBonus);
        this.fuelUntil = fuelUntil;
        this.autoSell = autoSell;
        this.autoSellOn = autoSellOn;
        this.earnings = Double.isFinite(earnings) ? Math.max(0, earnings) : 0;
        this.harvests = Math.max(0, harvests);
        this.dirty = false;
    }
}
