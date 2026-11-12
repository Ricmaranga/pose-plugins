package it.bamboo.spawners.gui.admin;

import it.bamboo.core.BambooCore;
import it.bamboo.core.gui.BambooGui;
import it.bamboo.core.gui.GuiButton;
import it.bamboo.core.util.Numbers;
import it.bamboo.spawners.BambooSpawners;
import it.bamboo.spawners.model.AccessRule;
import it.bamboo.spawners.model.StorageTier;
import it.bamboo.spawners.model.UnlockIds;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** One storage tier: its extra slots and its rule (enabled, availability, permission, scope, costs). */
public final class StorageTierEditMenu extends BambooGui<BambooSpawners> {

    private final int tier;

    public StorageTierEditMenu(BambooSpawners plugin, Player viewer, int tier) {
        super(plugin, viewer, "&8Storage tier " + tier, 4);
        this.tier = tier;
    }

    private StorageTier current() {
        return plugin.upgrades().storageTier(tier);
    }

    private void store(StorageTier t) {
        plugin.upgrades().setStorageTier(t);
        plugin.scheduleUpgradesSave();
    }

    /** A tier can't have fewer slots than the one before or more than the one after. */
    private int clampSlots(int slots) {
        StorageTier prev = plugin.upgrades().storageTier(tier - 1);
        StorageTier next = plugin.upgrades().storageTier(tier + 1);
        int min = prev == null ? 0 : prev.extraSlots();
        int max = next == null ? StorageTier.MAX_EXTRA_SLOTS : next.extraSlots();
        return Math.max(min, Math.min(max, slots));
    }

    @Override
    protected void build() {
        StorageTier t = current();
        if (t == null) {
            abort(plugin.messages().get("admin.level-missing"));
            return;
        }
        String unlockId = UnlockIds.storage(tier);
        setButton(GuiButton.builder().material(Material.CHEST_MINECART).name("&eStorage tier " + tier)
                .lore("&7Unlock id: &f" + unlockId, "&7Bought from the storage menu, after tier " + (tier - 1) + ".")
                .slot(4).build());
        for (GuiButton b : RuleButtons.create(plugin, this, viewer, new int[]{10, 11, 12, 13, 14},
                () -> {
                    StorageTier cur = current();
                    return cur == null ? AccessRule.OPEN : cur.rule();
                },
                rule -> {
                    StorageTier cur = current();
                    if (cur != null) store(cur.withRule(rule));
                }, unlockId, "Storage tier " + tier)) {
            setButton(b);
        }
        setButton(GuiButton.builder().material(Material.CHEST).amount(Math.max(1, Math.min(64, t.extraSlots() / 9)))
                .name("&eExtra slots: &f+" + t.extraSlots())
                .lore("&7Total extra slots at this tier, added to", "&7the level's storage slots.", "",
                        "&aLeft &7+9   &cRight &7-9", "&eShift-left &7type a number")
                .slot(16)
                .onLeft(e -> {
                    StorageTier cur = current();
                    if (cur != null) store(cur.withSlots(clampSlots(cur.extraSlots() + 9)));
                    refresh();
                })
                .onRight(e -> {
                    StorageTier cur = current();
                    if (cur != null) store(cur.withSlots(clampSlots(cur.extraSlots() - 9)));
                    refresh();
                })
                .onShiftLeft(e -> {
                    close();
                    BambooCore.get().chatInput().prompt(plugin, viewer,
                            plugin.messages().get("admin.enter-value", "stat", "extra slots", "min", clampSlots(0), "max", clampSlots(StorageTier.MAX_EXTRA_SLOTS)),
                            text -> {
                                Integer v = Numbers.parseInt(text);
                                StorageTier cur = current();
                                if (v == null) plugin.messages().send(viewer, "command.invalid-number", "input", text);
                                else if (cur != null) store(cur.withSlots(clampSlots(v)));
                                open();
                            }, this::open);
                }).build());
        setButton(GuiButton.backButton(27, e -> navigate(() -> new StorageTierListMenu(plugin, viewer, 0))));
        fillEmpty(GuiButton.filler(0, Material.GRAY_STAINED_GLASS_PANE));
    }
}
