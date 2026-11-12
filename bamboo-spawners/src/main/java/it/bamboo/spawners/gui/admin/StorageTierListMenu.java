package it.bamboo.spawners.gui.admin;

import it.bamboo.core.gui.ConfirmGui;
import it.bamboo.core.gui.GuiButton;
import it.bamboo.core.gui.PaginatedGui;
import it.bamboo.spawners.BambooSpawners;
import it.bamboo.spawners.model.StorageTier;
import it.bamboo.spawners.model.UnlockIds;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

/** Storage upgrade tiers (upgrades.yml storage-upgrades): add one after the last, remove the last, edit each. */
public final class StorageTierListMenu extends PaginatedGui<BambooSpawners, StorageTier> {

    public StorageTierListMenu(BambooSpawners plugin, Player viewer, int page) {
        super(plugin, viewer, "&8Storage upgrades", 4, page);
    }

    @Override
    protected List<StorageTier> entries() {
        return plugin.upgrades().storageTiers();
    }

    @Override
    protected GuiButton entryButton(StorageTier t, int slot) {
        List<String> lore = new ArrayList<>();
        lore.add("&7Extra slots: &f+" + t.extraSlots());
        lore.add("&7Enabled: " + (t.rule().enabled() ? "&ayes" : "&cno"));
        lore.add("&7Availability: &f" + t.rule().availability());
        lore.add("&7Unlock id: &f" + UnlockIds.storage(t.tier()));
        lore.add("&7Costs:");
        lore.addAll(List.of(plugin.feedback().costLines(t.rule().price()).split("\n")));
        lore.add("");
        lore.add("&eClick to edit");
        return GuiButton.builder().material(Material.CHEST_MINECART).amount(Math.min(64, t.tier()))
                .name("&eStorage tier " + t.tier()).lore(lore).slot(slot)
                .onLeft(e -> navigate(() -> new StorageTierEditMenu(plugin, viewer, t.tier())))
                .build();
    }

    @Override
    protected GuiButton emptyButton(int slot) {
        return GuiButton.builder().material(Material.BARRIER).name("&7No storage upgrades")
                .lore("&7Storage only grows with the spawner level.").slot(slot).build();
    }

    @Override
    protected void decorate() {
        int size = inventory.getSize();
        setButton(GuiButton.backButton(size - 9, e -> navigate(() -> new AdminMenu(plugin, viewer))));
        setButton(GuiButton.builder().material(Material.BOOK).name("&eStorage upgrades")
                .lore("&7Bought from the storage menu,", "&7separately from the spawner level.",
                        "&7Each tier's extra slots are added to", "&7the level's storage slots (x stack size",
                        "&7with capacity-scales-with-stack).")
                .slot(size - 8).build());
        setButton(GuiButton.builder().material(Material.EMERALD).name("&aAdd a tier")
                .lore("&7Adds tier " + (plugin.upgrades().maxStorageTier() + 1) + " with 9 more slots,",
                        "&7disabled and free until you edit it.", "", "&eClick to add")
                .slot(size - 1)
                .onLeft(e -> {
                    plugin.upgrades().addStorageTier();
                    plugin.scheduleUpgradesSave();
                    refresh();
                }).build());
        int top = plugin.upgrades().maxStorageTier();
        if (top > 0) {
            setButton(GuiButton.builder().material(Material.LAVA_BUCKET).name("&cRemove the last tier")
                    .lore("&7Spawners that bought it keep the", "&7highest tier left (their data is kept).", "", "&cShift-right-click &7to remove")
                    .slot(size - 2)
                    .onShiftRight(e -> navigate(() -> new ConfirmGui(plugin, viewer, "&4Remove storage tier " + top + "?", List.of(),
                            () -> {
                                if (plugin.upgrades().maxStorageTier() == top) {
                                    plugin.upgrades().removeLastStorageTier();
                                    plugin.scheduleUpgradesSave();
                                }
                                new StorageTierListMenu(plugin, viewer, 0).open();
                            },
                            () -> new StorageTierListMenu(plugin, viewer, 0).open())))
                    .build());
        }
    }
}
