package it.bamboo.trophies.gui.admin;

import it.bamboo.core.gui.BambooGui;
import it.bamboo.core.gui.GuiButton;
import it.bamboo.trophies.BambooTrophies;
import it.bamboo.trophies.config.TrophiesSettings;
import it.bamboo.trophies.model.Trophy;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** Showcase size, title and default blocks for every player; changes are written to config.yml at once. */
public final class ShowcaseSettingsMenu extends BambooGui<BambooTrophies> {

    public ShowcaseSettingsMenu(BambooTrophies plugin, Player viewer) {
        super(plugin, viewer, "&4&lShowcase Settings", 4);
    }

    private void reopen() {
        new ShowcaseSettingsMenu(plugin, viewer).open();
    }

    @Override
    protected void build() {
        TrophiesSettings s = plugin.settings();
        int rows = s.rows;

        setButton(GuiButton.builder().material(Material.RED_STAINED_GLASS_PANE).name("&c- Decrease Rows")
                .lore("&7Current: &f" + rows + " rows").slot(10).onClick(e -> {
                    if (rows <= 1) return;
                    int lastSlot = (rows - 1) * 9 - 1;
                    for (Trophy t : plugin.trophies().all()) {
                        if (t.slot() > lastSlot) {
                            plugin.messages().send(viewer, "admin.rows-blocked", "id", t.id(), "slot", t.slot());
                            return;
                        }
                    }
                    set("showcase.rows", rows - 1);
                    refresh();
                }).build());
        setButton(GuiButton.builder().material(Material.CHEST).name("&eShowcase Size")
                .lore("&7Rows: &f" + rows, "&7Total slots: &f" + rows * 9).amount(rows).slot(13).build());
        setButton(GuiButton.builder().material(Material.LIME_STAINED_GLASS_PANE).name("&a+ Increase Rows")
                .lore("&7Current: &f" + rows + " rows").slot(16).onClick(e -> {
                    if (rows >= 6) return;
                    set("showcase.rows", rows + 1);
                    refresh();
                }).build());

        setButton(GuiButton.builder().material(Material.NAME_TAG).name("&eShowcase Title")
                .lore("&7Current: &f" + s.showcaseTitle, "", "&a▶ Click to change").slot(19).onClick(e -> {
                    close();
                    Prompts.ask(plugin, viewer, "admin.enter-title", input -> {
                        set("showcase.title", input);
                        plugin.messages().send(viewer, "admin.title-updated");
                        reopen();
                    }, this::reopen);
                }).build());

        setButton(GuiButton.builder().material(s.emptyMaterial).name("&eEmpty Slot Block")
                .lore("&7Current: &f" + s.emptyMaterial.name(), "&7Used for slots without their own", "&7colour in config.yml (empty-slot.slots).",
                        "", "&a▶ Click to change").slot(22)
                .onClick(e -> askMaterial("admin.enter-empty-material", "showcase.empty-slot.material", "admin.empty-material-updated"))
                .build());
        setButton(GuiButton.builder().material(s.lockedMaterial).name("&eLocked Slot Block")
                .lore("&7Current: &f" + s.lockedMaterial.name(), "&7Trophies can override it in their editor.", "", "&a▶ Click to change").slot(25)
                .onClick(e -> askMaterial("admin.enter-locked-material", "showcase.locked-slot.material", "admin.locked-slot-material-updated"))
                .build());

        setButton(GuiButton.backButton(27, e -> navigate(() -> new AdminMenu(plugin, viewer))));
        setButton(GuiButton.closeButton(31));
        fillEmpty(GuiButton.filler(0, Material.BLACK_STAINED_GLASS_PANE));
    }

    private void askMaterial(String promptKey, String path, String doneKey) {
        close();
        Prompts.ask(plugin, viewer, promptKey, input -> {
            Material m = Material.matchMaterial(input);
            if (m == null || !m.isItem() || m.isAir()) {
                plugin.messages().send(viewer, "admin.unknown-material", "input", input);
            } else {
                set(path, m.name());
                plugin.messages().send(viewer, doneKey);
            }
            reopen();
        }, this::reopen);
    }

    private void set(String path, Object value) {
        plugin.getConfig().set(path, value);
        plugin.saveSettings();
    }
}
