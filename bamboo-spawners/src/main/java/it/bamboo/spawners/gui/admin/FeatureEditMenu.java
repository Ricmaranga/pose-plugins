package it.bamboo.spawners.gui.admin;

import it.bamboo.core.gui.GuiButton;
import it.bamboo.core.gui.BambooGui;
import it.bamboo.spawners.BambooSpawners;
import it.bamboo.spawners.model.Feature;
import it.bamboo.spawners.model.UnlockIds;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** Edits a feature's rule (virtual storage / chest link): who may buy it and what it costs in game. */
public final class FeatureEditMenu extends BambooGui<BambooSpawners> {

    private final Feature feature;

    public FeatureEditMenu(BambooSpawners plugin, Player viewer, Feature feature) {
        super(plugin, viewer, "&8Feature: " + feature.displayName(), 3);
        this.feature = feature;
    }

    @Override
    protected void build() {
        String id = UnlockIds.feature(feature);
        Material icon = switch (feature) {
            case VIRTUAL_STORAGE -> Material.ENDER_CHEST;
            case CHEST_LINK -> Material.HOPPER;
            case FILTER -> Material.COMPARATOR;
        };
        String what = switch (feature) {
            case VIRTUAL_STORAGE -> "&7Mobs stop spawning; their loot and XP go into a storage you can sell from.";
            case CHEST_LINK -> "&7Loot goes straight into a linked chest (needs virtual storage).";
            case FILTER -> "&7The owner picks which drops are kept (needs virtual storage).";
        };
        setButton(GuiButton.builder().material(icon)
                .name("&d" + feature.displayName())
                .lore(what,
                        "",
                        "&7Typical store setup: &fLOCKED&7, scope &fCREDIT&7, no costs.",
                        "&7Store command: &f/spawners unlock {player} " + id + " 1")
                .slot(4).build());
        for (GuiButton b : RuleButtons.create(plugin, this, viewer, new int[]{11, 12, 13, 14, 15},
                () -> plugin.upgrades().feature(feature),
                rule -> {
                    plugin.upgrades().setFeature(feature, rule);
                    plugin.scheduleUpgradesSave();
                }, id, feature.displayName())) {
            setButton(b);
        }
        setButton(GuiButton.backButton(18, e -> navigate(() -> new AdminMenu(plugin, viewer))));
        fillEmpty(GuiButton.filler(0, Material.GRAY_STAINED_GLASS_PANE));
    }
}
