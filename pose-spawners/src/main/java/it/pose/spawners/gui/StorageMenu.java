package it.pose.spawners.gui;

import it.pose.core.PoseCore;
import it.pose.core.economy.Currency;
import it.pose.core.gui.GuiButton;
import it.pose.core.gui.ItemTemplate;
import it.pose.core.gui.PaginatedGui;
import it.pose.core.text.Text;
import it.pose.core.util.Numbers;
import it.pose.core.util.Players;
import it.pose.spawners.PoseSpawners;
import it.pose.spawners.config.GuiConfig;
import it.pose.spawners.model.SpawnerData;
import it.pose.spawners.service.SellService;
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
public final class StorageMenu extends PaginatedGui<PoseSpawners, Map.Entry<Material, Long>> implements SpawnerView {

    private static final String MENU = "storage-menu";
    private final SpawnerData data;

    public StorageMenu(PoseSpawners plugin, Player viewer, SpawnerData data, int page) {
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

    @Override
    protected List<Map.Entry<Material, Long>> entries() {
        if (!plugin.registry().isLive(data) || !data.hasVirtualStorage()) {
            abort(plugin.messages().get("spawner.gone"));
            return List.of();
        }
        return new ArrayList<>(data.storage().snapshot().entrySet());
    }

    @Override
    protected GuiButton entryButton(Map.Entry<Material, Long> entry, int slot) {
        Material m = entry.getKey();
        long amount = entry.getValue();
        GuiConfig g = plugin.guiConfig();
        Ph ph = Ph.of()
                .put("item", plugin.names().material(m))
                .put("amount", Numbers.format(amount))
                .put("value", sellValue(m, amount));
        ItemTemplate t = g.template(MENU + ".item", ItemTemplate.of(slot, m, "&f{item}", "&7Stored: &f{amount}"));
        return t.withMaterial(m).withSlot(slot).toBuilder(ph.array())
                .amount((int) Math.max(1, Math.min(m.getMaxStackSize(), amount)))
                .onLeft(e -> take(m, m.getMaxStackSize()))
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
        Currency c = PoseCore.get().currencies().get(plugin.sell().currency());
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
            Currency c = PoseCore.get().currencies().get(plugin.sell().currency());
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
        while (level < 10000 && it.pose.core.economy.builtin.ExpMath.totalForLevel(level + 1) <= xp) level++;
        return level;
    }
}
