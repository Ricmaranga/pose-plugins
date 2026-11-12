package it.bamboo.spawners.gui.admin;

import it.bamboo.core.gui.ConfirmGui;
import it.bamboo.core.gui.GuiButton;
import it.bamboo.core.gui.PaginatedGui;
import it.bamboo.spawners.BambooSpawners;
import it.bamboo.spawners.model.LevelTrack;
import it.bamboo.spawners.service.Names;
import org.bukkit.Material;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

/**
 * Level tracks: the default one plus optional per-mob overrides (e.g. Blaze spawners with their own levels/prices).
 * Also holds the two "cost scales with stack size" switches.
 */
public final class TrackListMenu extends PaginatedGui<BambooSpawners, LevelTrack> {

    public TrackListMenu(BambooSpawners plugin, Player viewer, int page) {
        super(plugin, viewer, "&8Level tracks", 4, page);
    }

    @Override
    protected List<LevelTrack> entries() {
        return new ArrayList<>(plugin.upgrades().tracks());
    }

    @Override
    protected GuiButton entryButton(LevelTrack t, int slot) {
        Material icon = t.isDefault() ? Material.NETHER_STAR : Names.eggOf(EntityType.valueOf(t.id()));
        GuiButton.Builder b = GuiButton.builder().material(icon)
                .name(t.isDefault() ? "&eDefault track" : "&e" + plugin.names().entity(EntityType.valueOf(t.id())) + " track")
                .lore(t.isDefault() ? "&7Used by every mob without its own track." : "&7Overrides the default for this mob.",
                        "&7Levels: &f" + t.maxLevel(),
                        "",
                        "&eLeft-click &7to edit levels",
                        t.isDefault() ? "" : "&cShift-right-click &7to delete this override")
                .slot(slot)
                .onLeft(e -> navigate(() -> new LevelListMenu(plugin, viewer, t.id(), 0)));
        if (!t.isDefault()) {
            b.onShiftRight(e -> navigate(() -> new ConfirmGui(plugin, viewer, "&4Delete " + t.id() + " track?",
                    List.of("&7Spawners of this mob will use", "&7the default track again."),
                    () -> {
                        plugin.upgrades().removeOverride(t.id());
                        plugin.scheduleUpgradesSave();
                        new TrackListMenu(plugin, viewer, page).open();
                    },
                    () -> new TrackListMenu(plugin, viewer, page).open())));
        }
        return b.build();
    }

    @Override
    protected void decorate() {
        int size = inventory.getSize();
        setButton(GuiButton.backButton(size - 9, e -> navigate(() -> new AdminMenu(plugin, viewer))));
        boolean lv = plugin.upgrades().scaleLevelCost();
        boolean ft = plugin.upgrades().scaleFeatureCost();
        setButton(GuiButton.toggle(size - 3, "&eLevel cost x stack size", lv, e -> {
            plugin.upgrades().setScaleLevelCost(!plugin.upgrades().scaleLevelCost());
            plugin.scheduleUpgradesSave();
            refresh();
        }));
        setButton(GuiButton.toggle(size - 2, "&eFeature cost x stack size", ft, e -> {
            plugin.upgrades().setScaleFeatureCost(!plugin.upgrades().scaleFeatureCost());
            plugin.scheduleUpgradesSave();
            refresh();
        }));
        setButton(GuiButton.builder().material(Material.EMERALD).name("&aAdd a per-mob track")
                .lore("&7Starts as a copy of the default track.", "", "&eClick to pick a mob").slot(size - 1)
                .onLeft(e -> navigate(() -> new EntityPickerMenu(plugin, viewer, type -> {
                    plugin.upgrades().createOverride(type);
                    plugin.scheduleUpgradesSave();
                    new LevelListMenu(plugin, viewer, type.name(), 0).open();
                }, () -> new TrackListMenu(plugin, viewer, page).open()))).build());
    }
}
