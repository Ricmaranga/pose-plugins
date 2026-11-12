package it.bamboo.spawners.gui.admin;

import it.bamboo.core.BambooCore;
import it.bamboo.core.gui.GuiButton;
import it.bamboo.core.gui.BambooGui;
import it.bamboo.core.util.Numbers;
import it.bamboo.spawners.BambooSpawners;
import it.bamboo.spawners.model.AccessRule;
import it.bamboo.spawners.model.LevelTrack;
import it.bamboo.spawners.model.SpawnerLevel;
import it.bamboo.spawners.model.UnlockIds;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/**
 * Edits one level: every stat (left +, right -, shift = x10, Q = type an exact value) and, from level 2 on,
 * its rule (enabled, availability, permission, unlock scope, costs). Changes apply immediately.
 */
public final class LevelEditMenu extends BambooGui<BambooSpawners> {

    private static final int[] STAT_SLOTS = {10, 11, 12, 13, 14, 15, 16};
    private static final Material[] STAT_ICONS = {Material.CLOCK, Material.CLOCK, Material.ZOMBIE_HEAD, Material.CHAIN,
            Material.ENDER_EYE, Material.COMPASS, Material.CHEST};

    private final String trackId;
    private final int level;

    public LevelEditMenu(BambooSpawners plugin, Player viewer, String trackId, int level) {
        super(plugin, viewer, "&8" + trackId + " • level " + level, 5);
        this.trackId = trackId;
        this.level = level;
    }

    private SpawnerLevel current() {
        LevelTrack t = plugin.upgrades().trackById(trackId);
        if (t == null || level > t.maxLevel()) return null;
        return t.get(level);
    }

    private void store(SpawnerLevel updated) {
        LevelTrack t = plugin.upgrades().trackById(trackId);
        if (t == null) return;
        t.set(updated);
        plugin.scheduleUpgradesSave();
    }

    @Override
    protected void build() {
        SpawnerLevel l = current();
        if (l == null) {
            abort(plugin.messages().get("admin.level-missing"));
            return;
        }
        SpawnerLevel.Stat[] stats = SpawnerLevel.Stat.values();
        for (int i = 0; i < stats.length; i++) {
            SpawnerLevel.Stat stat = stats[i];
            int value = l.get(stat);
            String extra = (stat == SpawnerLevel.Stat.MIN_DELAY || stat == SpawnerLevel.Stat.MAX_DELAY)
                    ? " &7(" + String.format(java.util.Locale.US, "%.1f", value / 20.0) + "s)" : "";
            setButton(GuiButton.builder().material(STAT_ICONS[i])
                    .name("&e" + stat.display)
                    .lore("&7Value: &f" + value + extra,
                            "&7Allowed: &f" + stat.min + " - " + stat.max,
                            "",
                            "&aLeft &7+" + stat.step + "  &cRight &7-" + stat.step,
                            "&aShift-left &7+" + stat.step * 10 + "  &cShift-right &7-" + stat.step * 10,
                            "&eQ (drop key) &7type an exact value")
                    .slot(STAT_SLOTS[i])
                    .onLeft(e -> change(stat, stat.step))
                    .onRight(e -> change(stat, -stat.step))
                    .onShiftLeft(e -> change(stat, stat.step * 10))
                    .onShiftRight(e -> change(stat, -stat.step * 10))
                    .onDrop(e -> typeValue(stat))
                    .build());
        }

        if (level == 1) {
            setButton(GuiButton.builder().material(Material.GLASS_BOTTLE).name("&7Base level")
                    .lore("&7Every new spawner starts here,", "&7so level 1 has no cost or rule.").slot(31).build());
        } else {
            String unlockId = UnlockIds.level(level);
            for (GuiButton b : RuleButtons.create(plugin, this, viewer, new int[]{28, 29, 30, 32, 34},
                    () -> {
                        SpawnerLevel c = current();
                        return c == null ? AccessRule.OPEN : c.rule();
                    },
                    rule -> {
                        SpawnerLevel c = current();
                        if (c != null) store(c.withRule(rule));
                    }, unlockId, trackId + " level " + level)) {
                setButton(b);
            }
        }
        setButton(GuiButton.builder().material(Material.BOOK).name("&eLevel " + level + " of &f" + trackId)
                .lore("&7Changes are saved automatically and", "&7applied to placed spawners within a second.",
                        level > 1 ? "&7Unlock id: &f" + UnlockIds.level(level) : "")
                .slot(4).build());
        setButton(GuiButton.backButton(36, e -> navigate(() -> new LevelListMenu(plugin, viewer, trackId, 0))));
        fillEmpty(GuiButton.filler(0, Material.GRAY_STAINED_GLASS_PANE));
    }

    private void change(SpawnerLevel.Stat stat, int delta) {
        SpawnerLevel l = current();
        if (l == null) return;
        store(l.with(stat, l.get(stat) + delta));
        refresh();
    }

    private void typeValue(SpawnerLevel.Stat stat) {
        close();
        BambooCore.get().chatInput().prompt(plugin, viewer,
                plugin.messages().get("admin.enter-value", "stat", stat.display, "min", stat.min, "max", stat.max),
                text -> {
                    Integer v = Numbers.parseInt(text);
                    SpawnerLevel l = current();
                    if (v == null) plugin.messages().send(viewer, "command.invalid-number", "input", text);
                    else if (l != null) store(l.with(stat, v));
                    open();
                }, this::open);
    }
}
