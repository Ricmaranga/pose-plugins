package it.bamboo.trophies.gui.admin;

import it.bamboo.core.gui.BambooGui;
import it.bamboo.core.gui.GuiButton;
import it.bamboo.trophies.BambooTrophies;
import it.bamboo.trophies.model.Trophy;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** The showcase layout: pick a free slot for the trophy (yellow = current, red = taken, green = free). */
public final class SlotPickerMenu extends BambooGui<BambooTrophies> {

    private final String trophyId;

    public SlotPickerMenu(BambooTrophies plugin, Player viewer, String trophyId) {
        super(plugin, viewer, "&4&lPick Slot for: &e" + nameOf(plugin, trophyId), plugin.settings().rows);
        this.trophyId = trophyId;
    }

    private static String nameOf(BambooTrophies plugin, String id) {
        Trophy t = plugin.trophies().get(id);
        return t == null ? "&cUnknown" : t.name();
    }

    @Override
    protected void build() {
        Trophy editing = plugin.trophies().get(trophyId);
        if (editing == null) {
            abort(plugin.messages().get("trophy.not-found"));
            return;
        }
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            Trophy occupant = plugin.trophies().bySlot(slot);
            boolean current = editing.slot() == slot;
            boolean taken = !current && occupant != null && !occupant.id().equals(trophyId);
            Material icon = current ? Material.YELLOW_STAINED_GLASS_PANE : taken ? Material.RED_STAINED_GLASS_PANE : Material.LIME_STAINED_GLASS_PANE;
            String name = current ? "&e★ Current Slot (" + slot + ")" : taken ? "&c✖ Taken (" + slot + ")" : "&a✔ Available (" + slot + ")";
            String info = current ? "&7This trophy is here." : taken ? "&7Occupied by: &f" + occupant.id() : "&7Click to assign this slot";
            int target = slot;
            setButton(GuiButton.builder().material(icon).name(name).lore(info).slot(slot).onClick(e -> {
                if (taken) {
                    plugin.messages().send(viewer, "admin.slot-taken", "slot", target);
                    return;
                }
                editing.setSlot(target);
                plugin.trophies().changed(editing);
                plugin.messages().send(viewer, "admin.slot-updated", "slot", target);
                navigate(() -> new TrophyEditorMenu(plugin, viewer, trophyId));
            }).build());
        }
    }
}
