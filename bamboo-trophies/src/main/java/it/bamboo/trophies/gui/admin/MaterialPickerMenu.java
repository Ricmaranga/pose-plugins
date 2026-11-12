package it.bamboo.trophies.gui.admin;

import it.bamboo.core.gui.GuiButton;
import it.bamboo.core.gui.PaginatedGui;
import it.bamboo.trophies.BambooTrophies;
import it.bamboo.trophies.model.Trophy;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

/**
 * Picks the trophy's display block or its locked block: browse every item, type a name, or (display only) paste a
 * custom head texture. The locked block can also go back to the config default.
 */
public final class MaterialPickerMenu extends PaginatedGui<BambooTrophies, Material> {

    /** Which of the trophy's blocks is being picked. */
    public enum Target {
        DISPLAY,
        LOCKED
    }

    private static List<Material> pickable;

    private final String trophyId;
    private final Target target;

    public MaterialPickerMenu(BambooTrophies plugin, Player viewer, String trophyId, Target target, int page) {
        super(plugin, viewer, "&4&lPick " + (target == Target.LOCKED ? "Locked" : "Display") + " Block", 6, page);
        this.trophyId = trophyId;
        this.target = target;
    }

    /** Every item material, computed once (the material list never changes while the server runs). */
    private static List<Material> pickable() {
        if (pickable == null) {
            List<Material> list = new ArrayList<>();
            for (Material m : Material.values()) {
                if (m.isItem() && !m.isAir() && !m.name().startsWith("LEGACY_")) list.add(m);
            }
            pickable = List.copyOf(list);
        }
        return pickable;
    }

    @Override
    protected List<Material> entries() {
        return pickable();
    }

    @Override
    protected GuiButton entryButton(Material material, int slot) {
        return GuiButton.builder().material(material).name("&f" + material.name()).lore("&7Click to select").slot(slot)
                .onClick(e -> {
                    apply(material);
                    navigate(this::editor);
                }).build();
    }

    @Override
    protected void decorate() {
        int size = inventory.getSize();
        setButton(GuiButton.backButton(size - 9, e -> navigate(this::editor)));
        if (target == Target.DISPLAY) {
            setButton(GuiButton.builder().material(Material.PLAYER_HEAD).name("&dSet Custom Head (Base64)")
                    .lore("&7Click to use a custom skull", "&7by pasting a Base64 texture.").slot(size - 8)
                    .onClick(e -> askHead()).build());
        } else {
            setButton(GuiButton.builder().material(Material.BARRIER).name("&eUse Config Default")
                    .lore("&7Locked slots of this trophy use", "&7showcase.locked-slot.material.").slot(size - 8)
                    .onClick(e -> {
                        Trophy t = plugin.trophies().get(trophyId);
                        if (t != null) {
                            t.setLockedMaterial(null);
                            plugin.trophies().changed(t);
                            plugin.messages().send(viewer, "admin.locked-material-default");
                        }
                        navigate(this::editor);
                    }).build());
        }
        setButton(GuiButton.builder().material(Material.OAK_SIGN).name("&eSearch by Name")
                .lore("&7Type a material name in chat", "&7e.g. 'DIAMOND_BLOCK'").slot(size - 1)
                .onClick(e -> askName()).build());
    }

    private TrophyEditorMenu editor() {
        return new TrophyEditorMenu(plugin, viewer, trophyId);
    }

    private void reopenEditor() {
        editor().open();
    }

    private void apply(Material material) {
        Trophy t = plugin.trophies().get(trophyId);
        if (t == null) return;
        if (target == Target.LOCKED) {
            t.setLockedMaterial(material);
            plugin.messages().send(viewer, "admin.locked-material-set", "material", material.name());
        } else {
            t.setMaterial(material);
            t.setCustomHeadTexture(null); // a plain block replaces a custom head
            plugin.messages().send(viewer, "admin.material-set", "material", material.name());
        }
        plugin.trophies().changed(t);
    }

    private void askName() {
        close();
        int page = this.page;
        Prompts.ask(plugin, viewer, "admin.enter-material", input -> {
            Material m = Material.matchMaterial(input);
            if (m == null || !m.isItem() || m.isAir()) {
                plugin.messages().send(viewer, "admin.unknown-material", "input", input);
                new MaterialPickerMenu(plugin, viewer, trophyId, target, page).open();
                return;
            }
            apply(m);
            reopenEditor();
        }, this::reopenEditor);
    }

    private void askHead() {
        close();
        Prompts.ask(plugin, viewer, "admin.enter-head", input -> {
            Trophy t = plugin.trophies().get(trophyId);
            if (t != null) {
                if (input.equalsIgnoreCase("clear")) {
                    t.setCustomHeadTexture(null);
                    if (t.material() == Material.PLAYER_HEAD) t.setMaterial(Material.GOLD_BLOCK);
                    plugin.messages().send(viewer, "admin.head-removed");
                } else {
                    t.setCustomHeadTexture(input);
                    t.setMaterial(Material.PLAYER_HEAD);
                    plugin.messages().send(viewer, "admin.head-applied");
                }
                plugin.trophies().changed(t);
            }
            reopenEditor();
        }, this::reopenEditor);
    }
}
