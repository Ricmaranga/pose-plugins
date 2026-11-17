package it.bamboo.spawners.gui;

import it.bamboo.core.BambooCore;
import it.bamboo.core.economy.Currency;
import it.bamboo.core.gui.GuiButton;
import it.bamboo.core.gui.ItemTemplate;
import it.bamboo.core.gui.PaginatedGui;
import it.bamboo.core.text.Text;
import it.bamboo.core.util.Numbers;
import it.bamboo.core.util.Players;
import it.bamboo.spawners.BambooSpawners;
import it.bamboo.spawners.config.GuiConfig;
import it.bamboo.spawners.model.AccessRule;
import it.bamboo.spawners.model.Feature;
import it.bamboo.spawners.model.SpawnerData;
import it.bamboo.spawners.model.StorageTier;
import it.bamboo.spawners.model.UnlockIds;
import it.bamboo.spawners.service.AccessService;
import it.bamboo.spawners.service.SellService;
import it.bamboo.spawners.service.UpgradeService;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Virtual storage of one spawner. The icons only <i>display</i> the storage model: taking or selling changes the
 * model first and then the menu redraws, so nothing can be duplicated by fast clicks, closing, or two viewers.
 */
public final class StorageMenu extends PaginatedGui<BambooSpawners, StorageMenu.Stack> implements SpawnerView {

    private static final String MENU = "storage-menu";
    private final SpawnerData data;

    public StorageMenu(BambooSpawners plugin, Player viewer, SpawnerData data, int page) {
        super(plugin, viewer, plugin.guiConfig().title(MENU, "&8{type} storage").replace("{type}", plugin.names().entity(data.type())),
                plugin.guiConfig().rows(MENU, 6), page);
        this.data = data;
    }

    @Override
    public SpawnerData data() {
        return data;
    }

    @Override
    public void refreshView() {
        refresh();
    }

    @Override
    public void closeView() {
        close();
    }

    /** One icon: {@code amount} items of {@code material}, out of {@code total} stored. */
    public record Stack(Material material, int amount, long total) {
    }

    /**
     * Every stored item split into stacks as a chest would hold them: full stacks first, the remainder last.
     * The icon count equals {@link it.bamboo.spawners.model.VirtualStorage#usedSlots()}, so it is bounded by capacity.
     */
    @Override
    protected List<Stack> entries() {
        if (!plugin.registry().isLive(data) || !data.hasVirtualStorage()) {
            abort(plugin.messages().get("spawner.gone"));
            return List.of();
        }
        List<Stack> stacks = new ArrayList<>(data.storage().usedSlots());
        for (Map.Entry<Material, Long> e : data.storage().snapshot().entrySet()) {
            Material m = e.getKey();
            long total = e.getValue();
            int max = Math.max(1, m.getMaxStackSize());
            for (long left = total; left > 0; left -= max) stacks.add(new Stack(m, (int) Math.min(max, left), total));
        }
        return stacks;
    }

    @Override
    protected GuiButton entryButton(Stack stack, int slot) {
        Material m = stack.material();
        GuiConfig g = plugin.guiConfig();
        Ph ph = Ph.of()
                .put("item", plugin.names().material(m))
                .put("amount", Numbers.format(stack.total()))
                .put("stack_amount", stack.amount())
                .put("value", sellValue(m, stack.total()));
        ItemTemplate t = g.template(MENU + ".item", ItemTemplate.of(slot, m, "&f{item}", "&7Stored: &f{amount}"));
        return t.withMaterial(m).withSlot(slot).toBuilder(ph.array())
                .amount(stack.amount())
                // Takes what this icon shows; the model is per material, so any stack of it is the same stack.
                .onLeft(e -> take(m, stack.amount()))
                .onShiftLeft(e -> take(m, Long.MAX_VALUE))
                .onRight(e -> {
                    SellService.Result r = plugin.sellService().sellOne(viewer, data, m);
                    report(r);
                })
                .build();
    }

    private String sellValue(Material m, long amount) {
        double price = plugin.sell().price(m);
        if (price <= 0 || !plugin.sell().enabled()) return plugin.messages().raw("sell.not-sellable", "&cnot sellable");
        Currency c = BambooCore.get().currencies().get(plugin.sell().currency());
        double value = plugin.sellService().value(viewer, m, amount);
        return c == null ? Numbers.format(value) : c.format(value);
    }

    private void take(Material m, long wanted) {
        int space = Players.spaceFor(viewer, new ItemStack(m));
        long n = Math.min(wanted, space);
        if (n <= 0) {
            plugin.messages().send(viewer, "storage.inventory-full");
            return;
        }
        long removed = data.storage().take(m, n);
        if (removed > 0) {
            Players.giveOrDrop(viewer, new ItemStack(m), (int) removed);
            data.markDirty();
            plugin.views().now(data);
        }
    }

    private void report(SellService.Result r) {
        if (r.ok()) {
            Currency c = BambooCore.get().currencies().get(plugin.sell().currency());
            plugin.messages().send(viewer, r.messageKey(), "items", Numbers.format(r.items()),
                    "total", c == null ? Numbers.format(r.total()) : c.format(r.total()));
        } else {
            plugin.messages().send(viewer, r.messageKey());
        }
    }

    @Override
    protected void decorate() {
        GuiConfig g = plugin.guiConfig();
        int size = inventory.getSize();
        Ph ph = Ph.of()
                .put("storage_used", data.storage().usedSlots())
                .put("storage_max", data.storage().capacity())
                .put("xp", Numbers.format(data.storage().xp()))
                .put("levels", Text.apply("{n}", "n", approxLevels(data.storage().xp())));
        setButton(g.template(MENU + ".back", ItemTemplate.of(size - 9, Material.ARROW, "&c← Back")).toBuilder(ph.array())
                .onClick(e -> navigate(() -> new SpawnerMenu(plugin, viewer, data))).build());
        setButton(g.template(MENU + ".info", ItemTemplate.of(size - 8, Material.BOOK, "&eStorage")).toBuilder(ph.array()).build());
        setButton(g.template(MENU + ".collect-xp", ItemTemplate.of(size - 2, Material.EXPERIENCE_BOTTLE, "&aCollect XP")).toBuilder(ph.array())
                .onLeft(e -> collectXp()).build());
        if (plugin.sell().enabled()) {
            setButton(g.template(MENU + ".sell-all", ItemTemplate.of(size - 1, Material.GOLD_INGOT, "&6Sell all")).toBuilder(ph.array())
                    .onLeft(e -> report(plugin.sellService().sellAll(viewer, data))).build());
        }
        buildStorageUpgrade(g, size);
        buildFilter(g, size);
    }

    /** Next storage tier (upgrades.yml storage-upgrades), or "fully upgraded". Hidden when there are no tiers. */
    private void buildStorageUpgrade(GuiConfig g, int size) {
        int max = plugin.upgrades().maxStorageTier();
        if (max == 0) return;
        int tier = Math.min(data.storageTier(), max);
        int level = Math.min(data.level(), plugin.upgrades().track(data.type()).maxLevel());
        Ph ph = Ph.of()
                .put("tier", tier)
                .put("max_tier", max)
                .put("slots", data.storage().capacity());
        StorageTier next = plugin.upgrades().storageTier(tier + 1);
        if (next == null) {
            setButton(g.template(MENU + ".upgrade-max", ItemTemplate.of(size - 7, Material.CHEST, "&6Storage fully upgraded"))
                    .toBuilder(ph.array()).build());
            return;
        }
        if (!next.rule().enabled() && !g.flag("spawner-menu.show-disabled-features", false)) return;
        String unlockId = UnlockIds.storage(next.tier());
        AccessService.Denial denial = plugin.access().check(viewer, next.rule(), unlockId);
        ph.put("next_tier", next.tier())
                .put("next_slots", plugin.lifecycle().capacity(data, level, next.tier()))
                .put("costs", plugin.feedback().costLines(next.rule().price().multiply(plugin.upgradeService().storageMultiplier(data))))
                .put("status", plugin.feedback().status(denial))
                .put("unlock", unlockId)
                .put("credits", plugin.unlocks().get(viewer.getUniqueId(), unlockId).credits());
        setButton(g.template(MENU + ".upgrade", ItemTemplate.of(size - 7, Material.CHEST_MINECART, "&aUpgrade storage"))
                .toBuilder(ph.array())
                .onLeft(e -> {
                    if (denial != AccessService.Denial.NONE) {
                        plugin.feedback().denied(viewer, denial, next.rule(), unlockId);
                        return;
                    }
                    if (plugin.upgradeService().upgradeStorage(viewer, data) == UpgradeService.Result.OK) {
                        plugin.messages().send(viewer, "upgrade.storage-done", "slots", data.storage().capacity(), "tier", data.storageTier());
                    }
                    refresh();
                }).build());
    }

    /** Opens the filter, or offers to buy it (upgrades.yml features.filter). */
    private void buildFilter(GuiConfig g, int size) {
        AccessRule rule = plugin.upgrades().feature(Feature.FILTER);
        if (data.hasFilter()) {
            int discarded = countDiscardedDrops();
            Ph ph = Ph.of().put("discarded", discarded).put("kept", FilterMenu.drops(plugin, data).size() - discarded);
            setButton(g.template(MENU + ".filter", ItemTemplate.of(size - 3, Material.HOPPER, "&bLoot filter")).toBuilder(ph.array())
                    .onLeft(e -> navigate(() -> new FilterMenu(plugin, viewer, data, getPage()))).build());
            return;
        }
        if (!rule.enabled() && !g.flag("spawner-menu.show-disabled-features", false)) return;
        String unlockId = UnlockIds.feature(Feature.FILTER);
        AccessService.Denial denial = plugin.access().check(viewer, rule, unlockId);
        Ph ph = Ph.of()
                .put("costs", plugin.feedback().costLines(rule.price().multiply(plugin.upgradeService().featureMultiplier(data))))
                .put("status", plugin.feedback().status(denial))
                .put("unlock", unlockId)
                .put("credits", plugin.unlocks().get(viewer.getUniqueId(), unlockId).credits());
        setButton(g.template(MENU + ".filter-buy", ItemTemplate.of(size - 3, Material.HOPPER, "&bLoot filter")).toBuilder(ph.array())
                .onLeft(e -> {
                    if (denial != AccessService.Denial.NONE) {
                        plugin.feedback().denied(viewer, denial, rule, unlockId);
                        return;
                    }
                    if (plugin.upgradeService().buyFeature(viewer, data, Feature.FILTER) == UpgradeService.Result.OK) {
                        navigate(() -> new FilterMenu(plugin, viewer, data, getPage()));
                    } else {
                        refresh();
                    }
                }).build());
    }

    private int countDiscardedDrops() {
        int n = 0;
        for (Material m : FilterMenu.drops(plugin, data)) if (data.isDiscarded(m)) n++;
        return n;
    }

    private void collectXp() {
        long xp = data.storage().takeXp(Long.MAX_VALUE);
        if (xp <= 0) {
            plugin.messages().send(viewer, "storage.no-xp");
            return;
        }
        long left = xp;
        while (left > 0) {
            int n = (int) Math.min(Integer.MAX_VALUE / 2, left);
            viewer.giveExp(n);
            left -= n;
        }
        data.markDirty();
        plugin.messages().send(viewer, "storage.xp-collected", "xp", Numbers.format(xp));
        plugin.views().now(data);
    }

    /** Rough levels-from-zero equivalent, only for display. */
    private static int approxLevels(long xp) {
        int level = 0;
        while (level < 10000 && it.bamboo.core.economy.builtin.ExpMath.totalForLevel(level + 1) <= xp) level++;
        return level;
    }
}
