package it.bamboo.trophies.gui.admin;

import it.bamboo.core.gui.GuiButton;
import it.bamboo.core.gui.PaginatedGui;
import it.bamboo.trophies.BambooTrophies;
import it.bamboo.trophies.model.Trophy;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.UUID;

/** Every trophy, sorted by showcase slot: click to edit, shift-click to delete, emerald to create. */
public final class TrophyListMenu extends PaginatedGui<BambooTrophies, Trophy> {

    public TrophyListMenu(BambooTrophies plugin, Player viewer, int page) {
        super(plugin, viewer, "&4&lTrophies", 6, page);
    }

    @Override
    protected List<Trophy> entries() {
        return plugin.trophies().sortedBySlot();
    }

    @Override
    protected GuiButton entryButton(Trophy trophy, int slot) {
        GuiButton.Builder b = GuiButton.builder().slot(slot).name("&e" + trophy.name()).lore(
                "&7ID: &f" + trophy.id(),
                "&7Slot: &f" + trophy.slot(),
                "&7Material: &f" + trophy.material().name(),
                "&7Mode: &f" + trophy.placementMode().name(),
                "",
                "&a▶ Left-click to edit",
                "&c▶ Shift-click to delete");
        if (trophy.hasCustomHead()) b.skullTexture(trophy.customHeadTexture());
        else b.material(trophy.material());
        String id = trophy.id();
        return b.onLeft(e -> navigate(() -> new TrophyEditorMenu(plugin, viewer, id)))
                .onShiftLeft(e -> {
                    plugin.trophies().delete(id);
                    plugin.messages().send(viewer, "admin.deleted", "id", id);
                    refresh();
                })
                .build();
    }

    @Override
    protected void decorate() {
        int size = inventory.getSize();
        setButton(GuiButton.backButton(size - 9, e -> navigate(() -> new AdminMenu(plugin, viewer))));
        setButton(GuiButton.builder().material(Material.EMERALD).name("&a+ Create New Trophy")
                .lore("&7Instantly creates a new trophy", "&7with a unique ID.").slot(size - 1)
                .onClick(e -> create()).build());
    }

    private void create() {
        int free = plugin.trophies().firstFreeSlot(plugin.settings().maxSlots());
        if (free < 0) {
            plugin.messages().send(viewer, "admin.showcase-full");
            return;
        }
        String id = UUID.randomUUID().toString();
        Trophy trophy = Trophy.createDefault(id);
        trophy.setSlot(free);
        plugin.trophies().put(trophy);
        plugin.messages().send(viewer, "admin.created", "id", id);
        navigate(() -> new TrophyEditorMenu(plugin, viewer, id));
    }
}
