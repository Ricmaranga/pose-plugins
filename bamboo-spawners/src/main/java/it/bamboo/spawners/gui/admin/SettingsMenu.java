package it.bamboo.spawners.gui.admin;

import it.bamboo.core.gui.GuiButton;
import it.bamboo.core.gui.BambooGui;
import it.bamboo.spawners.BambooSpawners;
import org.bukkit.Material;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

import java.util.List;

/**
 * Common config.yml switches without editing the file. Each change is written to config.yml and applied to
 * the running server (holograms rebuilt, stats re-applied) about a second later.
 */
public final class SettingsMenu extends BambooGui<BambooSpawners> {

    private record Toggle(String path, String label, String description) {
    }

    private record Cycle(String path, String label, List<String> values) {
    }

    private record NumberSetting(String path, String label, int step, int min, int max) {
    }

    private static final List<Toggle> TOGGLES = List.of(
            new Toggle("stacking.enabled", "Stacking", "Right-click a spawner with the same spawner item."),
            new Toggle("stacking.require-same-level", "Stack: same level only", "Off: item level must be >= stack level."),
            new Toggle("holograms.enabled", "Holograms", "Floating text above spawners."),
            new Toggle("limits.enabled", "Per-player limits", "bbspawners.limit.<n> raises the default."),
            new Toggle("limits.count-stacked", "Limits count stacks", "A stack of 5 counts as 5 spawners."),
            new Toggle("mining.require-silk-touch", "Require Silk Touch", "For player-placed spawners."),
            new Toggle("mining.owner-only", "Owner-only breaking", "Others can't break placed spawners."),
            new Toggle("access.owner-only-menu", "Owner-only menu", "Others can't open/upgrade spawners."),
            new Toggle("mining.drop-to-inventory", "Drop to inventory", "Mined spawners go straight to the inventory."),
            new Toggle("mining.sneak-breaks-whole-stack", "Sneak breaks whole stack", "Otherwise one spawner per break."),
            new Toggle("natural-spawners.adopt", "Adopt dungeon spawners", "Dungeon spawners can be upgraded too."),
            new Toggle("natural-spawners.mineable", "Mine dungeon spawners", "Needs bbspawners.mine.natural."),
            new Toggle("spawn-eggs.allow-type-change", "Spawn-egg mob change", "Also needs bbspawners.eggchange."),
            new Toggle("virtual-storage.require-player-nearby", "Virtual: need player nearby", "Like vanilla activation range."),
            new Toggle("virtual-storage.stop-when-full", "Virtual: pause when full", "Saves CPU on full storages."),
            new Toggle("virtual-storage.capacity-scales-with-stack", "Storage x stack size", "Bigger stacks, bigger storage."),
            new Toggle("spawned-mobs.no-ai", "Spawned mobs without AI", "Mobs from normal spawners stand still."));

    private static final List<Cycle> CYCLES = List.of(
            new Cycle("explosions.mode", "Explosions", List.of("PROTECT", "DROP", "DESTROY")),
            new Cycle("virtual-storage.items-on-break", "Stored items on break", List.of("BLOCK", "DROP", "GIVE", "DELETE")),
            new Cycle("virtual-storage.xp-on-break", "Stored XP on break", List.of("BLOCK", "DROP", "GIVE", "DELETE")));

    private static final List<NumberSetting> NUMBERS = List.of(
            new NumberSetting("limits.default", "Default limit", 1, 0, 100000),
            new NumberSetting("stacking.max-stack", "Max stack size", 1, 1, 100000),
            new NumberSetting("stacking.max-spawn-count", "Stack: max mobs per spawn", 1, 1, 256),
            new NumberSetting("chest-link.radius", "Chest link radius", 1, 1, 64));

    public SettingsMenu(BambooSpawners plugin, Player viewer) {
        super(plugin, viewer, "&8Settings", 6);
    }

    @Override
    protected void build() {
        FileConfiguration c = plugin.getConfig();
        int slot = 0;
        for (Toggle t : TOGGLES) {
            boolean v = c.getBoolean(t.path());
            setButton(GuiButton.builder().material(v ? Material.LIME_DYE : Material.GRAY_DYE)
                    .name((v ? "&a" : "&c") + t.label())
                    .lore("&7" + t.description(), "&8" + t.path(), "", "&7Now: " + (v ? "&aon" : "&coff"), "&eClick to toggle")
                    .slot(slot++)
                    .onLeft(e -> {
                        plugin.getConfig().set(t.path(), !plugin.getConfig().getBoolean(t.path()));
                        plugin.saveSettings();
                        refresh();
                    }).build());
        }
        slot = 27;
        for (Cycle cy : CYCLES) {
            String v = c.getString(cy.path(), cy.values().get(0)).toUpperCase(java.util.Locale.ROOT);
            setButton(GuiButton.builder().material(Material.REPEATER)
                    .name("&e" + cy.label() + ": &f" + v)
                    .lore("&8" + cy.path(), "&7Options: &f" + String.join(", ", cy.values()), "", "&eClick to cycle")
                    .slot(slot++)
                    .onLeft(e -> {
                        String cur = plugin.getConfig().getString(cy.path(), cy.values().get(0)).toUpperCase(java.util.Locale.ROOT);
                        int idx = cy.values().indexOf(cur);
                        plugin.getConfig().set(cy.path(), cy.values().get((idx + 1) % cy.values().size()));
                        plugin.saveSettings();
                        refresh();
                    }).build());
        }
        slot = 36;
        for (NumberSetting n : NUMBERS) {
            int v = c.getInt(n.path());
            setButton(GuiButton.builder().material(Material.PAPER)
                    .name("&e" + n.label() + ": &f" + v)
                    .lore("&8" + n.path(), "", "&aLeft &7+" + n.step() + "  &cRight &7-" + n.step(),
                            "&aShift-left &7+" + n.step() * 10 + "  &cShift-right &7-" + n.step() * 10)
                    .slot(slot++)
                    .onLeft(e -> add(n, n.step()))
                    .onRight(e -> add(n, -n.step()))
                    .onShiftLeft(e -> add(n, n.step() * 10))
                    .onShiftRight(e -> add(n, -n.step() * 10))
                    .build());
        }
        setButton(GuiButton.backButton(45, e -> navigate(() -> new AdminMenu(plugin, viewer))));
        setButton(GuiButton.builder().material(Material.BOOK).name("&eMore options")
                .lore("&7Everything else (item names, hologram lines,", "&7mining tools, containers...) is in config.yml.",
                        "&7Edit it, then use Reload in the admin menu.").slot(49).build());
        fillEmpty(GuiButton.filler(0, Material.GRAY_STAINED_GLASS_PANE));
    }

    private void add(NumberSetting n, int delta) {
        int v = Math.max(n.min(), Math.min(n.max(), plugin.getConfig().getInt(n.path()) + delta));
        plugin.getConfig().set(n.path(), v);
        plugin.saveSettings();
        refresh();
    }
}
