package it.bamboo.spawners.gui.admin;

import it.bamboo.core.gui.ConfirmGui;
import it.bamboo.core.gui.GuiButton;
import it.bamboo.core.gui.BambooGui;
import it.bamboo.spawners.BambooSpawners;
import it.bamboo.spawners.model.AccessRule;
import it.bamboo.spawners.model.ShopCategory;
import it.bamboo.spawners.model.ShopEntry;
import it.bamboo.spawners.model.UnlockIds;
import it.bamboo.spawners.service.Names;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

/** Edits one shop entry: level sold, rule (enabled, availability, permission, scope, price) and deletion. */
public final class ShopEntryEditMenu extends BambooGui<BambooSpawners> {

    private final String entryId;

    public ShopEntryEditMenu(BambooSpawners plugin, Player viewer, String entryId) {
        super(plugin, viewer, "&8Shop entry: " + entryId, 4);
        this.entryId = entryId;
    }

    private ShopEntry entry() {
        return plugin.shop().entry(entryId);
    }

    private void store(ShopEntry updated) {
        ShopCategory c = plugin.shop().category(updated.category());
        if (c == null) return;
        c.replace(updated);
        plugin.scheduleShopSave();
    }

    @Override
    protected void build() {
        ShopEntry e = entry();
        if (e == null) {
            abort(plugin.messages().get("shop.entry-unavailable"));
            return;
        }
        String unlockId = UnlockIds.shop(e.id());
        int max = plugin.upgrades().track(e.type()).maxLevel();
        setButton(GuiButton.builder().material(Names.eggOf(e.type()))
                .name("&e" + plugin.names().entity(e.type()) + " spawner")
                .lore("&7Entry id: &f" + e.id(), "&7Category: &f" + e.category(),
                        "&7Unlock id: &f" + unlockId, "&7Price is per spawner (x quantity).")
                .slot(4).build());
        for (GuiButton b : RuleButtons.create(plugin, this, viewer, new int[]{10, 11, 12, 13, 14},
                () -> {
                    ShopEntry cur = entry();
                    return cur == null ? AccessRule.OPEN : cur.rule();
                },
                rule -> {
                    ShopEntry cur = entry();
                    if (cur != null) store(cur.withRule(rule));
                }, unlockId, e.id())) {
            setButton(b);
        }
        setButton(GuiButton.builder().material(Material.EXPERIENCE_BOTTLE).amount(Math.min(64, e.level()))
                .name("&eLevel sold: &f" + e.level())
                .lore("&7Max level of this mob: &f" + max, "", "&aLeft &7+1   &cRight &7-1")
                .slot(16)
                .onLeft(ev -> {
                    ShopEntry cur = entry();
                    if (cur != null && cur.level() < max) store(cur.withLevel(cur.level() + 1));
                    refresh();
                })
                .onRight(ev -> {
                    ShopEntry cur = entry();
                    if (cur != null && cur.level() > 1) store(cur.withLevel(cur.level() - 1));
                    refresh();
                }).build());
        List<String> discountLore = new ArrayList<>(ShopAdminMenu.discountLore(plugin.shop().discountsFor(e)));
        discountLore.add(1, e.discounts() == null ? "&8Uses the shop's list." : "&8This entry's own list.");
        setButton(GuiButton.builder().material(Material.GOLD_NUGGET).name("&eBulk discounts")
                .lore(discountLore)
                .slot(22)
                .onLeft(ev -> navigate(() -> new BulkDiscountMenu(plugin, viewer, entryId)))
                .build());
        setButton(GuiButton.builder().material(Material.TNT).name("&cDelete entry")
                .lore("&cShift-right-click &7to delete").slot(31)
                .onShiftRight(ev -> navigate(() -> new ConfirmGui(plugin, viewer, "&4Delete " + entryId + "?",
                        List.of("&7Players can no longer buy it.", "&7Existing unlocks for it stay stored."),
                        () -> {
                            ShopEntry cur = entry();
                            if (cur != null) {
                                ShopCategory c = plugin.shop().category(cur.category());
                                if (c != null) c.remove(cur.id());
                                plugin.scheduleShopSave();
                                new ShopEntryListMenu(plugin, viewer, cur.category(), 0).open();
                            }
                        },
                        () -> new ShopEntryEditMenu(plugin, viewer, entryId).open())))
                .build());
        String category = e.category();
        setButton(GuiButton.backButton(27, ev -> navigate(() -> new ShopEntryListMenu(plugin, viewer, category, 0))));
        fillEmpty(GuiButton.filler(0, Material.GRAY_STAINED_GLASS_PANE));
    }
}
