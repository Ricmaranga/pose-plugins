package it.bamboo.minions.service;

import it.bamboo.core.BambooCore;
import it.bamboo.core.economy.Currency;
import it.bamboo.core.economy.CurrencyRegistry;
import it.bamboo.core.economy.Transactions;
import it.bamboo.core.gui.GuiConfig;
import it.bamboo.core.text.Messages;
import it.bamboo.core.text.Text;
import it.bamboo.core.util.BlockPos;
import it.bamboo.core.util.Numbers;
import it.bamboo.core.util.Players;
import it.bamboo.minions.BambooMinions;
import it.bamboo.minions.MinionsSettings;
import it.bamboo.minions.Roman;
import it.bamboo.minions.Words;
import it.bamboo.minions.model.Drop;
import it.bamboo.minions.model.Field;
import it.bamboo.minions.model.FieldPlan;
import it.bamboo.minions.model.Growth;
import it.bamboo.minions.model.Minion;
import it.bamboo.minions.model.MinionType;
import it.bamboo.minions.model.Production;
import it.bamboo.minions.model.Recipes;
import it.bamboo.minions.model.Storage;
import it.bamboo.minions.model.Tier;
import it.bamboo.minions.model.Upgrade;
import it.bamboo.minions.storage.MinionRepository;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.permissions.PermissionAttachmentInfo;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.UUID;
import java.util.random.RandomGenerator;

/** What players and admins do with minions, and keeping each one's farming up to date. Main thread only. */
public final class MinionService {

    private static final String LIMIT_PREFIX = "bbminions.limit.";

    private final BambooMinions plugin;
    private final RandomGenerator rng = new SplittableRandom();
    private final Map<UUID, MinionView> views = new HashMap<>();

    public MinionService(BambooMinions plugin) {
        this.plugin = plugin;
    }

    private MinionRegistry registry() {
        return plugin.registry();
    }

    private Messages messages() {
        return plugin.messages();
    }

    private static CurrencyRegistry currencies() {
        return BambooCore.get().currencies();
    }

    public RandomGenerator rng() {
        return rng;
    }

    // ------------------------------------------------------------------ farming

    public Tier tier(Minion m) {
        return plugin.catalog().tier(m.tier());
    }

    public int capacity(Minion m) {
        return tier(m).storage();
    }

    /** Seconds between harvests right now (fertilizer included); 0 for a minion whose type is gone. */
    public double seconds(Minion m) {
        MinionType type = plugin.catalog().type(m.type());
        if (type == null) return 0;
        return type.seconds(tier(m)) / (1 + m.fuelBonusAt(System.currentTimeMillis()) / 100.0);
    }

    public Production.Status status(Minion m) {
        return Production.status(m, capacity(m));
    }

    /**
     * Farms from the minion's last update until now.
     *
     * @param away it wasn't loaded in that time (farmed only with {@code away.enabled}, at most {@code away.max-hours})
     */
    public Production.Result advance(Minion m, boolean away) {
        long now = System.currentTimeMillis();
        MinionType type = plugin.catalog().type(m.type());
        if (type == null || (away && !plugin.settings().awayEnabled())) {
            m.lastWorked(now);
            return new Production.Result(0, 0, 0, status(m));
        }
        MinionsSettings s = plugin.settings();
        Tier tier = tier(m);
        Production.Rules rules = new Production.Rules(type.seconds(tier), tier.storage(), type.drops(),
                m.isOn(Upgrade.AUTO_SELL) && s.sellEnabled(), s.autoSellRate(), plugin.prices(), s.maxAwayMs(), recipes(m),
                m.discarded());
        return Production.advance(m, now, away, rules, rng);
    }

    // ------------------------------------------------------------------ loaded minions

    public MinionView view(Minion m) {
        return views.get(m.id());
    }

    /** Whether this entity is part of a loaded minion right now (its armour stand or one of its crops). */
    public boolean isLive(org.bukkit.entity.Entity entity) {
        for (MinionView v : views.values()) if (v.owns(entity)) return true;
        return false;
    }

    /** The minion's chunk loaded: show it with its grown field, then add what it farmed while away. */
    public void activate(Minion m) {
        activate(m, false);
    }

    /** @param planting just placed: it looks at its field and plants it spot by spot */
    public void activate(Minion m, boolean planting) {
        if (registry().isActive(m) || registry().get(m.id()) != m || !m.pos().isLoaded()) return;
        MinionType type = plugin.catalog().type(m.type());
        if (type == null) return; // its type was removed from minions.yml: it waits, saved, until it is back
        registry().setActive(m, true);
        MinionView v = new MinionView(plugin, m, type);
        views.put(m.id(), v);
        v.spawn(planting);
        advance(m, true);
        v.hologram(hologramLines(m, false), hologramLines(m, true));
    }

    /** The minion's chunk unloads: bring it up to now (the time after counts as away) and remove it from the world. */
    public void deactivate(Minion m) {
        if (!registry().isActive(m)) return;
        advance(m, false);
        registry().setActive(m, false);
        MinionView v = views.remove(m.id());
        if (v != null) v.despawn();
        m.markDirty();
    }

    /** After a reload: every loaded minion is shown again with the new types, field size and looks. */
    public void respawnAll() {
        List<Minion> loaded = registry().active();
        for (Minion m : loaded) deactivate(m);
        for (Minion m : registry().all()) if (m.pos().isLoaded()) activate(m);
    }

    /** Shutdown: everything brought up to now, removed from the world and saved. */
    public void shutdown() {
        for (Minion m : registry().active()) deactivate(m);
        flush(true, true);
    }

    /** Writes changed minions ({@code all}: every minion) to the database. */
    public void flush(boolean blocking, boolean all) {
        List<MinionRepository.Snapshot> rows = new ArrayList<>();
        for (Minion m : registry().all()) {
            if (all || m.isDirty()) {
                rows.add(MinionRepository.Snapshot.of(m));
                m.clean();
            }
        }
        plugin.repository().save(rows, blocking);
    }

    /** The hologram and open menus show the minion's new state. */
    public void changed(Minion m) {
        MinionView v = views.get(m.id());
        if (v != null) v.hologram(hologramLines(m, false), hologramLines(m, true));
        plugin.refreshMenus(m);
    }

    // ------------------------------------------------------------------ text shown in several places

    /**
     * The hologram's lines ({@code hologram.lines}). {@code forOthers}: the version everyone but the owner sees, with
     * {@code hologram.others} added (whose minion it is).
     */
    public List<String> hologramLines(Minion m, boolean forOthers) {
        GuiConfig g = plugin.gui();
        MinionType type = plugin.catalog().type(m.type());
        Object[] ph = {"name", type == null ? m.type() : type.name(), "tier", Roman.of(m.tier()), "status", statusText(m),
                "owner", m.ownerName()};
        List<String> lines = new ArrayList<>(Text.applyLines(g.lines("hologram.lines", List.of("{name} &8[&f{tier}&8]", "{status}")), ph));
        if (forOthers) lines.addAll(Text.applyLines(g.lines("hologram.others", List.of("&7Owner: &f{owner}")), ph));
        return lines;
    }

    /** "&a312&7/640", "&cStorage full!", "&cNeeds farmland around it". */
    public String statusText(Minion m) {
        GuiConfig g = plugin.gui();
        MinionType type = plugin.catalog().type(m.type());
        if (type == null) return g.string("status.unknown-type", "&cUnknown type");
        return switch (status(m)) {
            case NO_FIELD -> noField(m, type, g);
            case FULL -> g.string("status.full", "&cStorage full!");
            case WORKING -> Text.apply(g.string(m.fuelBonusAt(System.currentTimeMillis()) > 0 ? "status.fertilized" : "status.working",
                            m.fuelBonusAt(System.currentTimeMillis()) > 0 ? "&a{stored}&7/{capacity} &d✿" : "&a{stored}&7/{capacity}"),
                    "stored", Numbers.format(m.storage().total()), "capacity", Numbers.format(capacity(m)));
        };
    }

    /** Why it has nothing to farm: its field misses water, or room, or the soil itself. */
    private String noField(Minion m, MinionType type, GuiConfig g) {
        if (dry(m) > 0) {
            return type.growth() == Growth.CANE
                    ? Text.apply(g.string("status.dry-beside", "&cIts {crop} needs water next to it"), "crop", cropName(type))
                    : g.string("status.dry", "&cIts farmland needs water");
        }
        if (cramped(m) > 0) return Text.apply(g.string("status.no-room", "&cIts {crop} has no room to grow"), "crop", cropName(type));
        return Text.apply(g.string("status.no-field", "&cNeeds {soil} around it"), "soil", Words.either(type.soil()));
    }

    /** "sugar cane", "melon". */
    public static String cropName(MinionType type) {
        return Words.name(type.crop()).toLowerCase(Locale.ROOT);
    }

    /** The most spots its field can give it: every spot, every other one for cactus, the stems for melons. */
    public int fieldSize(MinionType type) {
        return FieldPlan.capacity(type.growth(), type.soil(), plugin.settings().radius());
    }

    /** Money in the sell currency, e.g. "$1,250.00". */
    public String money(double amount) {
        Currency c = currencies().get(plugin.settings().sellCurrency());
        return c == null ? Numbers.format(amount) : c.format(amount);
    }

    // ------------------------------------------------------------------ who may do what

    public boolean mayManage(Player p, Minion m) {
        return p.getUniqueId().equals(m.owner()) || p.hasPermission(BambooMinions.ADMIN);
    }

    /** {@code limits.default}, raised by {@code bbminions.limit.<n>} (highest wins); admins have none. */
    public int limit(Player p) {
        if (p.hasPermission(LIMIT_PREFIX + "unlimited") || p.hasPermission(BambooMinions.ADMIN)) return Integer.MAX_VALUE;
        int best = plugin.settings().defaultLimit();
        for (PermissionAttachmentInfo info : p.getEffectivePermissions()) {
            if (!info.getValue() || !info.getPermission().startsWith(LIMIT_PREFIX)) continue;
            Integer n = Numbers.parseInt(info.getPermission().substring(LIMIT_PREFIX.length()));
            if (n != null) best = Math.max(best, n);
        }
        return best;
    }

    // ------------------------------------------------------------------ placing and picking up

    /**
     * A minion item was placed where the head would go (the head itself is never placed). On top of a carpet the
     * minion stands on the carpet, in its block: the classic field is a carpet on a water block, with the farmland
     * around the water, a block lower than the minion.
     */
    public void place(Player p, MinionItems.Info info, Block head, EquipmentSlot hand) {
        Block below = head.getRelative(BlockFace.DOWN);
        Block at = below.getType().name().endsWith("_CARPET") ? below : head;
        MinionsSettings s = plugin.settings();
        MinionType type = plugin.catalog().type(info.type());
        if (!p.hasPermission(BambooMinions.USE)) {
            fail(p, "place.no-permission");
            return;
        }
        if (type == null) {
            fail(p, "place.unknown-type", "type", info.type());
            return;
        }
        if (s.isDisabled(at.getWorld().getName())) {
            fail(p, "place.disabled-world");
            return;
        }
        int limit = limit(p);
        if (registry().count(p.getUniqueId()) >= limit) {
            fail(p, "place.limit", "limit", limit);
            return;
        }
        BlockPos pos = BlockPos.of(at);
        if (registry().at(pos) != null || registry().overlapsAny(pos, s.radius())) {
            fail(p, "place.too-close", "side", Field.side(s.radius()));
            return;
        }
        if (p.getGameMode() != GameMode.CREATIVE) {
            PlayerInventory inv = p.getInventory();
            ItemStack held = inv.getItem(hand);
            if (held == null || plugin.items().read(held) == null) return;
            held.setAmount(held.getAmount() - 1);
            inv.setItem(hand, held.getAmount() > 0 ? held : null);
        }

        long now = System.currentTimeMillis();
        Minion m = new Minion(UUID.randomUUID(), p.getUniqueId(), p.getName(), type.id(),
                Math.min(info.tier(), plugin.catalog().maxTier()), pos, now, new Storage());
        if (info.fuelMs() > 0 && info.fuelBonus() > 0) m.fuel(info.fuelBonus(), now + info.fuelMs());
        for (Upgrade u : info.upgrades()) m.unlock(u);
        for (Material item : info.discarded()) m.discard(item, true);
        m.addHarvests(info.harvests());
        registry().add(m);
        plugin.repository().save(List.of(MinionRepository.Snapshot.of(m)), false);
        m.clean();
        // Next tick: the server has put back what was there before the (cancelled) head.
        s.sounds().place().play(p);
        messages().send(p, "place.placed", "name", type.name(), "count", registry().count(p.getUniqueId()),
                "limit", limit == Integer.MAX_VALUE ? "∞" : limit);
        plugin.tasks().later(() -> {
            activate(m, true);
            if (p.isOnline() && registry().isActive(m)) reportField(p, m, type);
        }, 1L);
    }

    /** Spots of a loaded minion that only miss water (0 when it isn't loaded). */
    public int dry(Minion m) {
        MinionView v = views.get(m.id());
        return v == null ? 0 : v.dry();
    }

    /** Spots of a loaded minion that only miss room to grow (0 when it isn't loaded). */
    public int cramped(Minion m) {
        MinionView v = views.get(m.id());
        return v == null ? 0 : v.cramped();
    }

    /** What the minion found around it, told to the player who just placed it. */
    private void reportField(Player p, Minion m, MinionType type) {
        int radius = plugin.settings().radius();
        if (m.spots() > 0) {
            messages().send(p, "place.field-found", "spots", m.spots(), "size", fieldSize(type));
        } else if (dry(m) > 0) {
            messages().send(p, type.growth() == Growth.CANE ? "place.field-dry-beside" : "place.field-dry",
                    "spots", dry(m), "crop", cropName(type));
        } else if (cramped(m) > 0) {
            messages().send(p, type.growth() == Growth.STEM ? "place.field-no-room-stems" : "place.field-no-room",
                    "crop", cropName(type));
        } else {
            messages().send(p, "place.field-none", "soil", Words.either(type.soil()), "side", Field.side(radius));
        }
    }

    /** Gives the minion back as an item, with its storage, tier and upgrades. */
    public boolean pickUp(Player p, Minion m) {
        MinionType type = plugin.catalog().type(m.type());
        if (type == null || !mayManage(p, m) || registry().get(m.id()) != m) return false;
        advance(m, !registry().isActive(m));
        int slots = slotsNeeded(p, m.storage().contents()) + 1;
        if (slots > freeSlots(p)) {
            fail(p, "pickup.inventory-full", "slots", slots);
            return false;
        }
        if (m.earnings() > 0 && payEarnings(p, List.of(m), "earnings.claimed") <= 0) {
            fail(p, "sell.unavailable"); // its unpaid money would be lost with it
            return false;
        }
        for (Map.Entry<Material, Integer> e : m.storage().contents().entrySet()) {
            Players.giveOrDrop(p, new ItemStack(e.getKey()), e.getValue());
        }
        m.storage().clear();
        long now = System.currentTimeMillis();
        int bonus = m.fuelBonusAt(now);
        MinionItems.Info info = new MinionItems.Info(m.type(), m.tier(), m.upgrades(), bonus,
                bonus > 0 ? m.fuelUntil() - now : 0, m.harvests(), m.discarded());
        Players.giveOrDrop(p, plugin.items().create(type, info, p), 1);
        remove(m);
        plugin.settings().sounds().pickup().play(p);
        messages().send(p, "pickup.done", "name", type.name());
        return true;
    }

    /** Deletes a minion: from the world, the menus and the database. */
    public void remove(Minion m) {
        registry().setActive(m, false);
        MinionView v = views.remove(m.id());
        if (v != null) v.despawn();
        registry().remove(m);
        plugin.repository().delete(m.id());
        plugin.refreshMenus(m);
    }

    /** Tells the owner, if online and not the admin who did it, that an admin deleted {@code count} of their minions. */
    public void tellRemoved(UUID owner, org.bukkit.command.CommandSender by, int count) {
        Player p = plugin.getServer().getPlayer(owner);
        if (p != null && !p.equals(by)) messages().send(p, "remove.yours-removed", "count", count);
    }

    // ------------------------------------------------------------------ storage

    /** Moves as much of the storage as fits into the inventory ({@code only}: just that item, at most {@code max}). */
    public void collect(Player p, Minion m, Material only, int max) {
        int moved = 0;
        boolean full = false;
        for (Material item : new ArrayList<>(m.storage().contents().keySet())) {
            if (only != null && item != only) continue;
            int want = Math.min(m.storage().get(item), only == null ? Integer.MAX_VALUE : max);
            int n = Math.min(want, Players.spaceFor(p, new ItemStack(item)));
            if (n < want) full = true;
            if (n <= 0) continue;
            Players.giveOrDrop(p, new ItemStack(item), n);
            m.storage().take(item, n);
            moved += n;
        }
        if (moved > 0) {
            m.markDirty();
            plugin.settings().sounds().pickup().play(p);
            messages().send(p, full ? "collect.partial" : "collect.done", "amount", Numbers.format(moved));
            changed(m);
        } else if (full) {
            fail(p, "collect.inventory-full");
        } else {
            messages().send(p, "collect.nothing");
        }
    }

    /** Sells everything in the storage that has a price, at the full price. */
    public void sell(Player p, Minion m) {
        MinionsSettings s = plugin.settings();
        if (!s.sellEnabled()) return;
        Currency c = currencies().get(s.sellCurrency());
        if (c == null || !c.isAvailable()) {
            fail(p, "sell.unavailable");
            return;
        }
        SellPrices prices = plugin.prices();
        double value = Production.worth(m.storage(), prices, 1);
        if (value <= 0) {
            fail(p, "sell.nothing");
            return;
        }
        int count = 0;
        for (Map.Entry<Material, Integer> e : m.storage().contents().entrySet()) if (prices.price(e.getKey()) > 0) count += e.getValue();
        // Paid first: if the payment fails the items stay.
        if (!c.deposit(p, value)) {
            fail(p, "sell.failed");
            return;
        }
        Production.sellAll(m.storage(), prices, 1);
        m.markDirty();
        s.sounds().sell().play(p);
        messages().send(p, "sell.sold", "amount", Numbers.format(count), "money", c.format(value));
        changed(m);
    }

    // ------------------------------------------------------------------ upgrades

    public void upgrade(Player p, Minion m) {
        int next = m.tier() + 1;
        if (next > plugin.catalog().maxTier()) {
            fail(p, "upgrade.max");
            return;
        }
        Tier tier = plugin.catalog().tier(next);
        if (registry().isActive(m)) advance(m, false); // the old speed counts until now
        Transactions.Result r = Transactions.purchase(p, tier.cost(), currencies(), () -> {
            m.tier(next);
            return true;
        });
        if (!r.ok()) {
            Transactions.notify(p, r, currencies());
            plugin.settings().sounds().error().play(p);
            return;
        }
        MinionView v = views.get(m.id());
        if (v != null) v.refreshEquipment();
        plugin.settings().sounds().upgrade().play(p);
        MinionType type = plugin.catalog().type(m.type());
        messages().send(p, "upgrade.done", "tier", Roman.of(next), "seconds", Words.seconds(type == null ? tier.seconds() : type.seconds(tier)),
                "storage", Numbers.format(tier.storage()));
        changed(m);
    }

    /**
     * An upgrade's button: buys it the first time (it is then on), afterwards switches it on and off. Switching
     * auto-smelt or auto-block on processes what is already stored; auto-sell sells a full storage at once.
     */
    public void upgrade(Player p, Minion m, Upgrade u) {
        MinionsSettings s = plugin.settings();
        MinionType type = plugin.catalog().type(m.type());
        if (type == null || (u == Upgrade.AUTO_SELL && !s.sellEnabled())) return;
        if (!useful(type, u)) {
            fail(p, "upgrades.useless");
            return;
        }
        if (registry().isActive(m)) advance(m, false); // what it farmed until now, with its old upgrades
        if (m.has(u)) {
            m.setOn(u, !m.isOn(u));
            messages().send(p, u.id() + (m.isOn(u) ? ".on" : ".off"));
            s.sounds().click().play(p);
        } else {
            Transactions.Result r = Transactions.purchase(p, s.upgradePrice(u), currencies(), () -> {
                m.unlock(u);
                return true;
            });
            if (!r.ok()) {
                Transactions.notify(p, r, currencies());
                s.sounds().error().play(p);
                return;
            }
            s.sounds().upgrade().play(p);
            messages().send(p, u.id() + ".unlocked", "rate", Math.round(s.autoSellRate() * 100));
        }
        if (m.isOn(u)) {
            if (u == Upgrade.AUTO_SELL) {
                if (registry().isActive(m)) advance(m, false);
            } else {
                Production.process(m.storage(), recipes(m));
                m.markDirty();
            }
        }
        changed(m);
    }

    /** Whether the upgrade does anything for this type (only a crop with a furnace recipe can use auto-smelt). */
    public boolean useful(MinionType type, Upgrade u) {
        Recipes r = plugin.settings().recipes();
        return switch (u) {
            case AUTO_SELL -> true;
            case AUTO_SMELT -> !r.smeltsFor(type.drops()).isEmpty();
            case AUTO_BLOCK -> !r.blocksFor(type.drops(), false).isEmpty() || !r.blocksFor(type.drops(), true).isEmpty();
            case ITEM_FILTER -> filterable(type).size() > 1;
        };
    }

    // ------------------------------------------------------------------ the item filter

    /** The different items this type harvests, in minions.yml's order: what its item filter can keep or throw away. */
    public static List<Material> filterable(MinionType type) {
        Set<Material> items = new LinkedHashSet<>();
        for (Drop d : type.drops()) items.add(d.item());
        return new ArrayList<>(items);
    }

    /** Whether the player can use the filter now: it's free ({@code filter.price}) or bought for this minion. */
    public boolean filterReady(Minion m) {
        return plugin.settings().filterPrice().isFree() || m.has(Upgrade.ITEM_FILTER);
    }

    /** Buys the item filter for this minion. */
    public boolean buyFilter(Player p, Minion m) {
        if (filterReady(m)) return true;
        Transactions.Result r = Transactions.purchase(p, plugin.settings().filterPrice(), currencies(), () -> {
            m.unlock(Upgrade.ITEM_FILTER);
            return true;
        });
        if (!r.ok()) {
            Transactions.notify(p, r, currencies());
            plugin.settings().sounds().error().play(p);
            return false;
        }
        plugin.settings().sounds().upgrade().play(p);
        messages().send(p, "filter.bought");
        changed(m);
        return true;
    }

    /**
     * Keeps or throws away one drop from now on ({@code only}: keep just this one). What is already stored stays.
     * It always keeps at least one of the items it harvests.
     */
    public void filter(Player p, Minion m, Material item, boolean only) {
        MinionType type = plugin.catalog().type(m.type());
        if (type == null || !filterReady(m)) return;
        if (registry().isActive(m)) advance(m, false); // what it harvested until now, with the old filter
        List<Material> items = filterable(type);
        if (only) {
            for (Material other : items) m.discard(other, other != item);
        } else if (m.isDiscarded(item)) {
            m.discard(item, false);
        } else {
            int kept = 0;
            for (Material other : items) if (!m.isDiscarded(other)) kept++;
            if (kept <= 1) {
                fail(p, "filter.keep-one");
                return;
            }
            m.discard(item, true);
        }
        plugin.settings().sounds().click().play(p);
        changed(m);
    }

    /** Filter off: everything is kept again. */
    public void keepAll(Player p, Minion m) {
        if (registry().isActive(m)) advance(m, false);
        m.keepAll();
        plugin.settings().sounds().click().play(p);
        changed(m);
    }

    /** The recipes of this minion's upgrades that are on. */
    public Recipes recipes(Minion m) {
        return plugin.settings().recipes().only(m.isOn(Upgrade.AUTO_SMELT), m.isOn(Upgrade.AUTO_BLOCK));
    }

    /**
     * Feeds fertilizer from the player's inventory: the item in hand if it is one, else the strongest they carry.
     * The same fertilizer adds time; a stronger one replaces a weaker one; a weaker one is refused while a stronger works.
     *
     * @param all as many as fit ({@code fertilizer.max-minutes}), else one
     */
    public void fertilize(Player p, Minion m, boolean all) {
        MinionsSettings s = plugin.settings();
        MinionsSettings.Fertilizer f = s.fertilizers().get(p.getInventory().getItemInMainHand().getType());
        if (f == null || count(p, f.item()) == 0) {
            f = null;
            for (MinionsSettings.Fertilizer candidate : s.fertilizerList()) {
                if (count(p, candidate.item()) > 0) {
                    f = candidate;
                    break;
                }
            }
        }
        if (f == null) {
            List<String> names = new ArrayList<>();
            for (MinionsSettings.Fertilizer x : s.fertilizerList()) names.add(Words.name(x.item()).toLowerCase());
            fail(p, "fertilizer.none", "items", String.join(", ", names));
            return;
        }
        long now = System.currentTimeMillis(), step = f.minutes() * 60_000L, cap = now + s.maxFertilizerMinutes() * 60_000L;
        int working = m.fuelBonusAt(now);
        if (working > f.speed()) {
            fail(p, "fertilizer.weaker", "time", Words.duration(m.fuelUntil() - now));
            return;
        }
        long until = working == f.speed() ? m.fuelUntil() : now;
        int have = count(p, f.item()), uses = 0;
        while (uses < (all ? have : Math.min(1, have)) && until + step <= cap) {
            until += step;
            uses++;
        }
        if (uses == 0) {
            fail(p, "fertilizer.full", "max", Words.duration(s.maxFertilizerMinutes() * 60_000L));
            return;
        }
        if (registry().isActive(m)) advance(m, false);
        p.getInventory().removeItem(new ItemStack(f.item(), uses));
        m.fuel(f.speed(), until);
        s.sounds().fertilize().play(p);
        messages().send(p, "fertilizer.used", "bonus", f.speed(), "time", Words.duration(until - now), "used", uses);
        changed(m);
    }

    // ------------------------------------------------------------------ auto-sell money

    /**
     * Pays the owner what these minions' auto-sell made.
     *
     * @param key message sent when something was paid (null = none)
     * @return the money paid
     */
    public double payEarnings(Player p, Collection<Minion> minions, String key) {
        double total = 0;
        for (Minion m : minions) total += m.earnings();
        if (total <= 0) return 0;
        Currency c = currencies().get(plugin.settings().sellCurrency());
        if (c == null || !c.isAvailable() || !c.deposit(p, total)) return 0; // kept for the next try
        for (Minion m : minions) m.takeEarnings();
        if (key != null) messages().send(p, key, "money", c.format(total));
        return total;
    }

    /** Pays every online owner (every {@code auto-sell.payout-minutes}). */
    public void payOnline() {
        for (Player p : plugin.getServer().getOnlinePlayers()) {
            List<Minion> owned = registry().owned(p.getUniqueId());
            if (!owned.isEmpty()) payEarnings(p, owned, "earnings.paid");
        }
    }

    // ------------------------------------------------------------------ helpers

    private void fail(Player p, String key, Object... placeholders) {
        messages().send(p, key, placeholders);
        plugin.settings().sounds().error().play(p);
    }

    /** Plain stacks only: those are what {@code removeItem(new ItemStack(item, n))} takes (a renamed one isn't). */
    private static int count(Player p, Material item) {
        int n = 0;
        for (ItemStack s : p.getInventory().getStorageContents()) {
            if (s != null && s.getType() == item && !s.hasItemMeta()) n += s.getAmount();
        }
        return n;
    }

    private static int freeSlots(Player p) {
        int n = 0;
        for (ItemStack s : p.getInventory().getStorageContents()) if (s == null || s.getType().isAir()) n++;
        return n;
    }

    /** Empty slots these items need, after topping up the plain stacks of them already in the inventory. */
    private static int slotsNeeded(Player p, Map<Material, Integer> items) {
        Map<Material, Integer> room = new HashMap<>();
        for (ItemStack s : p.getInventory().getStorageContents()) {
            if (s != null && items.containsKey(s.getType()) && !s.hasItemMeta()) {
                room.merge(s.getType(), Math.max(0, s.getMaxStackSize() - s.getAmount()), Integer::sum);
            }
        }
        int slots = 0;
        for (Map.Entry<Material, Integer> e : items.entrySet()) {
            int left = e.getValue() - room.getOrDefault(e.getKey(), 0), max = Math.max(1, e.getKey().getMaxStackSize());
            if (left > 0) slots += (left + max - 1) / max;
        }
        return slots;
    }
}
