package it.bamboo.trophies.gui;

import it.bamboo.core.gui.BambooGui;
import it.bamboo.core.gui.GuiButton;
import it.bamboo.trophies.BambooTrophies;
import it.bamboo.trophies.config.TrophiesSettings;
import it.bamboo.trophies.model.PlayerTrophyData;
import it.bamboo.trophies.model.Trophy;
import it.bamboo.trophies.service.PlacementService;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

import java.util.UUID;

/**
 * A player's trophy showcase. In your own showcase you place a trophy by dropping its item on any slot, by
 * shift-clicking it in your inventory, or by clicking an "available" slot while carrying it.
 * Viewing someone else's showcase is read-only.
 */
public final class ShowcaseMenu extends BambooGui<BambooTrophies> {

    private final UUID targetId;
    private final boolean readOnly;

    /** Your own showcase. */
    public ShowcaseMenu(BambooTrophies plugin, Player viewer) {
        this(plugin, viewer, viewer.getUniqueId(), false);
    }

    /** Someone else's showcase (always read-only). */
    public ShowcaseMenu(BambooTrophies plugin, Player viewer, UUID targetId) {
        this(plugin, viewer, targetId, true);
    }

    private ShowcaseMenu(BambooTrophies plugin, Player viewer, UUID targetId, boolean readOnly) {
        super(plugin, viewer, plugin.settings().showcaseTitle, plugin.settings().rows);
        this.targetId = targetId;
        this.readOnly = readOnly || !viewer.getUniqueId().equals(targetId);
    }

    @Override
    protected void build() {
        TrophiesSettings s = plugin.settings();
        PlayerTrophyData data = plugin.players().get(targetId);
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            Trophy trophy = plugin.trophies().bySlot(slot);
            if (trophy == null) {
                setButton(GuiButton.builder().material(s.emptyMaterial(slot)).name(s.emptyName).slot(slot).build());
                continue;
            }
            boolean placed = data.isPlaced(trophy.id());
            boolean available = !placed && (trophy.placementMode() == Trophy.PlacementMode.ALWAYS_PLACEABLE || data.isUnlocked(trophy.id()));
            if (placed) {
                setButton(trophyLook(trophy).name(trophy.name()).lore(trophy.lore())
                        .addLore(plugin.messages().rawLines("showcase.placed-lore")).slot(slot).build());
            } else if (available) {
                GuiButton.Builder b = GuiButton.builder().material(s.emptyMaterial(slot)).name(trophy.name())
                        .lore(plugin.messages().rawLines("showcase.available-lore")).enchanted(s.glowAvailable).slot(slot);
                if (!readOnly) {
                    String id = trophy.id();
                    b.onClick(e -> {
                        if (plugin.placement().placeFromInventory(viewer, id)) refresh();
                    });
                }
                setButton(b.build());
            } else {
                setButton(GuiButton.builder()
                        .material(trophy.lockedMaterial() != null ? trophy.lockedMaterial() : s.lockedMaterial)
                        .name(s.lockedName).lore(s.lockedLore).slot(slot).build());
            }
        }
    }

    private static GuiButton.Builder trophyLook(Trophy trophy) {
        GuiButton.Builder b = GuiButton.builder();
        return trophy.hasCustomHead() ? b.skullTexture(trophy.customHeadTexture()) : b.material(trophy.material());
    }

    /** Lets the owner pick up trophy items in their inventory to drop them onto the showcase. */
    @Override
    protected boolean allowPlayerInventoryClicks() {
        return !readOnly;
    }

    /** A trophy item dropped from the cursor onto any showcase slot. */
    @Override
    protected boolean onTopClick(InventoryClickEvent event) {
        if (readOnly) return false;
        ItemStack cursor = event.getCursor();
        String id = plugin.items().trophyId(cursor);
        if (id == null) return false;
        if (plugin.placement().place(viewer, id)) {
            event.getView().setCursor(PlacementService.minusOne(cursor));
            refresh();
        }
        return true;
    }

    /** Shift-click on a trophy item in the player's inventory places it (the move itself is already blocked). */
    @Override
    protected void onPlayerInventoryClick(InventoryClickEvent event) {
        if (readOnly || !event.getClick().isShiftClick() || event.getClickedInventory() == null) return;
        ItemStack clicked = event.getCurrentItem();
        String id = plugin.items().trophyId(clicked);
        if (id == null) return;
        event.setCancelled(true);
        if (plugin.placement().place(viewer, id)) {
            event.getClickedInventory().setItem(event.getSlot(), PlacementService.minusOne(clicked));
            refresh();
        }
    }
}
