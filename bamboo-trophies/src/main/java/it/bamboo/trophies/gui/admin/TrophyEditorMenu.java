package it.bamboo.trophies.gui.admin;

import it.bamboo.core.gui.BambooGui;
import it.bamboo.core.gui.GuiButton;
import it.bamboo.trophies.BambooTrophies;
import it.bamboo.trophies.model.Trophy;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

/** Edits one trophy. The trophy is looked up on every build, so a deleted or reloaded trophy is never edited stale. */
public final class TrophyEditorMenu extends BambooGui<BambooTrophies> {

    private final String trophyId;

    public TrophyEditorMenu(BambooTrophies plugin, Player viewer, String trophyId) {
        super(plugin, viewer, "&4&lEdit Trophy: &e" + nameOf(plugin, trophyId), 5);
        this.trophyId = trophyId;
    }

    private static String nameOf(BambooTrophies plugin, String id) {
        Trophy t = plugin.trophies().get(id);
        return t == null ? "&cUnknown" : t.name();
    }

    private void reopen() {
        new TrophyEditorMenu(plugin, viewer, trophyId).open();
    }

    @Override
    protected void build() {
        Trophy trophy = plugin.trophies().get(trophyId);
        if (trophy == null) {
            abort(plugin.messages().get("trophy.not-found"));
            return;
        }

        GuiButton.Builder preview = GuiButton.builder().name("&6&l" + trophy.name())
                .lore("&8—— Preview ——", "&7This is how the trophy looks", "&7in the showcase.").slot(4);
        if (trophy.hasCustomHead()) preview.skullTexture(trophy.customHeadTexture());
        else preview.material(trophy.material());
        setButton(preview.build());

        setButton(GuiButton.builder().material(Material.NAME_TAG).name("&eSet Name")
                .lore("&7Current: &f" + trophy.name(), "", "&a▶ Click to change").slot(10)
                .onClick(e -> {
                    close();
                    Prompts.ask(plugin, viewer, "admin.enter-name", input -> {
                        Trophy t = plugin.trophies().get(trophyId);
                        if (t != null) {
                            t.setName(input);
                            plugin.trophies().changed(t);
                            plugin.messages().send(viewer, "admin.name-updated", "name", input);
                        }
                        reopen();
                    }, this::reopen);
                }).build());

        setButton(GuiButton.builder().material(Material.COMPASS).name("&eSet Showcase Slot")
                .lore("&7Current: &f" + trophy.slot(), "&7Max: &f" + (plugin.settings().maxSlots() - 1), "",
                        "&a▶ Click to open slot picker").slot(12)
                .onClick(e -> navigate(() -> new SlotPickerMenu(plugin, viewer, trophyId))).build());

        setButton(GuiButton.builder().material(Material.CRAFTING_TABLE).name("&eSet Display Block")
                .lore("&7Current: &f" + trophy.material().name(), "", "&a▶ Click to open material picker").slot(14)
                .onClick(e -> navigate(() -> new MaterialPickerMenu(plugin, viewer, trophyId, MaterialPickerMenu.Target.DISPLAY, 0)))
                .build());

        String loreState = trophy.lore().isEmpty() ? "None" : trophy.lore().size() + " lines";
        setButton(GuiButton.builder().material(Material.PAPER).name("&bSet Trophy Lore")
                .lore("&7Current: &f" + loreState, "", "&a▶ Click to type new lore").slot(16)
                .onClick(e -> {
                    close();
                    plugin.messages().send(viewer, "admin.lore-intro");
                    askLoreLine(new ArrayList<>(), true);
                }).build());

        setButton(GuiButton.builder().material(Material.FIREWORK_STAR).name("&eSet Particle Color")
                .lore("&7Current: &fR=" + trophy.particleColor().getRed() + " G=" + trophy.particleColor().getGreen()
                        + " B=" + trophy.particleColor().getBlue(), "", "&a▶ Click to pick a color").slot(19)
                .onClick(e -> navigate(() -> new ColorPickerMenu(plugin, viewer, trophyId))).build());

        boolean unlockRequired = trophy.placementMode() == Trophy.PlacementMode.UNLOCK_REQUIRED;
        setButton(GuiButton.builder().material(unlockRequired ? Material.IRON_DOOR : Material.OAK_DOOR).name("&ePlacement Mode")
                .lore("&7Current: " + (unlockRequired ? "&cUnlock Required" : "&aAlways Placeable"), "",
                        unlockRequired ? "&7Players must unlock this trophy" : "&7Any player can place this trophy", "",
                        "&a▶ Click to toggle").slot(21)
                .onClick(e -> {
                    trophy.setPlacementMode(unlockRequired ? Trophy.PlacementMode.ALWAYS_PLACEABLE : Trophy.PlacementMode.UNLOCK_REQUIRED);
                    plugin.trophies().changed(trophy);
                    refresh();
                }).build());

        setButton(GuiButton.builder().material(Material.PAPER).name("&eTrophy ID")
                .lore("&7Current: &f" + trophy.id(), "", "&c⚠ IDs cannot be changed.").slot(23).build());

        Material locked = trophy.lockedMaterial();
        setButton(GuiButton.builder().material(locked != null ? locked : Material.BARRIER).name("&eSet Locked Block")
                .lore("&7Current: &f" + (locked != null ? locked.name() : "&7Default (config)"), "",
                        "&a▶ Click to open material picker").slot(25)
                .onClick(e -> navigate(() -> new MaterialPickerMenu(plugin, viewer, trophyId, MaterialPickerMenu.Target.LOCKED, 0)))
                .build());

        setButton(GuiButton.builder().material(Material.TNT).name("&c&lDelete Trophy")
                .lore("&7Permanently removes this trophy", "", "&c⚠ Shift-click to confirm").slot(31)
                .onLeft(e -> plugin.messages().send(viewer, "admin.delete-confirm"))
                .onShiftLeft(e -> {
                    plugin.trophies().delete(trophyId);
                    plugin.messages().send(viewer, "admin.deleted", "id", trophyId);
                    navigate(() -> new TrophyListMenu(plugin, viewer, 0));
                }).build());

        setButton(GuiButton.backButton(36, e -> navigate(() -> new TrophyListMenu(plugin, viewer, 0))));
        setButton(GuiButton.closeButton(40));
        fillEmpty(GuiButton.filler(0, Material.BLACK_STAINED_GLASS_PANE));
    }

    /** One lore line per chat message until "done"; cancel or timeout keeps the old lore. */
    private void askLoreLine(List<String> lines, boolean first) {
        // The intro already asks for the first line.
        Prompts.ask(plugin, viewer, first ? null : "admin.lore-next", input -> {
            if (input.equalsIgnoreCase("done")) {
                Trophy t = plugin.trophies().get(trophyId);
                if (t != null) {
                    t.setLore(lines);
                    plugin.trophies().changed(t);
                    plugin.messages().send(viewer, "admin.lore-updated");
                }
                reopen();
                return;
            }
            lines.add(input);
            plugin.messages().send(viewer, "admin.lore-added", "line", lines.size());
            askLoreLine(lines, false);
        }, this::reopen);
    }
}
