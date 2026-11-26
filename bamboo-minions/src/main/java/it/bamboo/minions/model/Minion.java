package it.bamboo.minions.model;

import it.bamboo.core.util.BlockPos;
import org.bukkit.Material;

import java.util.EnumSet;
import java.util.Set;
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
    /** Upgrades bought for it, and those of them that are on. */
    private final Set<Upgrade> upgrades = EnumSet.noneOf(Upgrade.class);
    private final Set<Upgrade> upgradesOn = EnumSet.noneOf(Upgrade.class);
    /** Drops its filter throws away: never stored. What isn't here is kept, so a drop added later is kept too. */
    private final Set<Material> discarded = EnumSet.noneOf(Material.class);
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

    /** Whether the upgrade was bought for it. */
    public boolean has(Upgrade u) {
        return upgrades.contains(u);
    }

    /** Bought and switched on. */
    public boolean isOn(Upgrade u) {
        return upgrades.contains(u) && upgradesOn.contains(u);
    }

    /** Bought: it starts switched on. */
    public void unlock(Upgrade u) {
        upgrades.add(u);
        upgradesOn.add(u);
        dirty = true;
    }

    public void setOn(Upgrade u, boolean on) {
        if (!upgrades.contains(u)) return;
        if (on) upgradesOn.add(u);
        else upgradesOn.remove(u);
        dirty = true;
    }

    public Set<Upgrade> upgrades() {
        return upgrades.isEmpty() ? EnumSet.noneOf(Upgrade.class) : EnumSet.copyOf(upgrades);
    }

    public Set<Material> discarded() {
        return discarded.isEmpty() ? EnumSet.noneOf(Material.class) : EnumSet.copyOf(discarded);
    }

    public boolean isDiscarded(Material item) {
        return discarded.contains(item);
    }

    /** The filter keeps ({@code false}) or throws away ({@code true}) this drop from now on. */
    public void discard(Material item, boolean throwAway) {
        boolean changed = throwAway ? discarded.add(item) : discarded.remove(item);
        if (changed) dirty = true;
    }

    /** Filter off: everything kept. */
    public void keepAll() {
        if (!discarded.isEmpty()) {
            discarded.clear();
            dirty = true;
        }
    }

    /** {@code "WHEAT_SEEDS,POISONOUS_POTATO"}, for the database and the item. */
    public String encodeDiscarded() {
        return encodeItems(discarded);
    }

    public static String encodeItems(Set<Material> items) {
        StringBuilder sb = new StringBuilder();
        for (Material m : items) sb.append(sb.isEmpty() ? "" : ",").append(m.name());
        return sb.toString();
    }

    /** Reads {@link #encodeItems}'s text; unknown items are skipped. */
    public static Set<Material> decodeItems(String text) {
        Set<Material> out = EnumSet.noneOf(Material.class);
        if (text == null || text.isBlank()) return out;
        for (String part : text.split(",")) {
            Material m = Material.matchMaterial(part.trim());
            if (m != null) out.add(m);
        }
        return out;
    }

    /** {@code "auto-sell:on,auto-block:off"}, for the database. */
    public String encodeUpgrades() {
        return Upgrade.encode(upgrades, upgradesOn);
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
    public void load(long lastWorked, double progress, int spots, int fuelBonus, long fuelUntil, String upgradesText,
                     String discardedText, double earnings, long harvests) {
        this.lastWorked = lastWorked;
        progress(progress);
        this.spots = spots;
        this.fuelBonus = Math.max(0, fuelBonus);
        this.fuelUntil = fuelUntil;
        this.upgrades.clear();
        this.upgradesOn.clear();
        Upgrade.decode(upgradesText, this.upgrades, this.upgradesOn);
        this.discarded.clear();
        this.discarded.addAll(decodeItems(discardedText));
        this.earnings = Double.isFinite(earnings) ? Math.max(0, earnings) : 0;
        this.harvests = Math.max(0, harvests);
        this.dirty = false;
    }
}
