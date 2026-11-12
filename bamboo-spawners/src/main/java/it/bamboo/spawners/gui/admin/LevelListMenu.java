package it.bamboo.spawners.gui.admin;

import it.bamboo.core.gui.ConfirmGui;
import it.bamboo.core.gui.GuiButton;
import it.bamboo.core.gui.PaginatedGui;
import it.bamboo.spawners.BambooSpawners;
import it.bamboo.spawners.model.LevelTrack;
import it.bamboo.spawners.model.SpawnerLevel;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

/** All levels of one track. Admins choose how many levels exist: add copies the top level, remove drops it. */
public final class LevelListMenu extends PaginatedGui<BambooSpawners, SpawnerLevel> {

    private final String trackId;

    public LevelListMenu(BambooSpawners plugin, Player viewer, String trackId, int page) {
        super(plugin, viewer, "&8Levels: " + trackId, 6, page);
        this.trackId = trackId;
    }

    private LevelTrack track() {
        return plugin.upgrades().trackById(trackId);
    }

    @Override
    protected List<SpawnerLevel> entries() {
        LevelTrack t = track();
        if (t == null) {
            abort(plugin.messages().get("admin.track-missing"));
            return List.of();
        }
        return new ArrayList<>(t.levels());
    }

    @Override
    protected GuiButton entryButton(SpawnerLevel l, int slot) {
        List<String> lore = new ArrayList<>();
        lore.add("&7Delay: &f" + l.minDelay() + "-" + l.maxDelay() + " ticks");
        lore.add("&7Mobs per spawn: &f" + l.spawnCount());
        lore.add("&7Max nearby: &f" + l.maxNearby());
        lore.add("&7Activation range: &f" + l.playerRange());
        lore.add("&7Spawn radius: &f" + l.spawnRange());
        lore.add("&7Storage slots: &f" + l.storageSlots());
        lore.add("");
        if (l.level() == 1) {
            lore.add("&8Base level (no cost)");
        } else {
            lore.add("&7Enabled: " + (l.rule().enabled() ? "&ayes" : "&cno"));
            lore.add("&7Availability: &f" + l.rule().availability());
            lore.add("&7Costs:");
            lore.addAll(List.of(plugin.feedback().costLines(l.rule().price()).split("\n")));
        }
        lore.add("");
        lore.add("&eClick to edit");
        return GuiButton.builder()
                .material(l.level() == 1 ? Material.GLASS_BOTTLE : Material.EXPERIENCE_BOTTLE)
                .amount(Math.min(64, l.level()))
                .name("&eLevel " + l.level())
                .lore(lore)
                .slot(slot)
                .onLeft(e -> navigate(() -> new LevelEditMenu(plugin, viewer, trackId, l.level())))
                .build();
    }

    @Override
    protected void decorate() {
        int size = inventory.getSize();
        setButton(GuiButton.backButton(size - 9, e -> navigate(() -> new TrackListMenu(plugin, viewer, 0))));
        setButton(GuiButton.builder().material(Material.EMERALD).name("&aAdd a level")
                .lore("&7Adds level " + (track() == null ? "?" : track().maxLevel() + 1) + " as a copy", "&7of the current top level.", "", "&eClick to add")
                .slot(size - 1)
                .onLeft(e -> {
                    LevelTrack t = track();
                    if (t == null) return;
                    if (t.addLevel() == null) {
                        plugin.messages().send(viewer, "admin.max-levels", "max", LevelTrack.MAX_LEVELS);
                        return;
                    }
                    plugin.scheduleUpgradesSave();
                    refresh();
                }).build());
        setButton(GuiButton.builder().material(Material.LAVA_BUCKET).name("&cRemove the top level")
                .lore("&7Spawners above the new maximum", "&7work as max level (their data is kept).", "", "&cShift-right-click &7to remove")
                .slot(size - 2)
                .onShiftRight(e -> {
                    LevelTrack t = track();
                    if (t == null || t.maxLevel() <= 1) {
                        plugin.messages().send(viewer, "admin.min-levels");
                        return;
                    }
                    int top = t.maxLevel();
                    navigate(() -> new ConfirmGui(plugin, viewer, "&4Remove level " + top + "?", List.of("&7Track: &f" + trackId),
                            () -> {
                                LevelTrack tt = track();
                                if (tt != null && tt.maxLevel() == top) {
                                    tt.removeLast();
                                    plugin.scheduleUpgradesSave();
                                }
                                new LevelListMenu(plugin, viewer, trackId, page).open();
                            },
                            () -> new LevelListMenu(plugin, viewer, trackId, page).open()));
                }).build());
    }
}
