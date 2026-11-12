package it.bamboo.core.gui;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.List;

/**
 * Reusable "are you sure?" dialog. Replaces one-off confirm menus such as Trophies' purge GUI.
 * Closing the dialog without choosing counts as cancel only if {@code cancelOnClose} is set.
 */
public final class ConfirmGui extends BambooGui<Plugin> {

    private final List<String> description;
    private final Runnable onConfirm;
    private final Runnable onCancel;
    private boolean decided;

    public ConfirmGui(Plugin plugin, Player viewer, String title, List<String> description, Runnable onConfirm, Runnable onCancel) {
        super(plugin, viewer, title, 3);
        this.description = description == null ? List.of() : new ArrayList<>(description);
        this.onConfirm = onConfirm;
        this.onCancel = onCancel;
    }

    @Override
    protected void build() {
        setButton(GuiButton.builder().material(Material.LIME_TERRACOTTA).name("&a&lConfirm").lore(description).slot(11)
                .onLeft(e -> {
                    if (decided) return;
                    decided = true;
                    close();
                    if (onConfirm != null) onConfirm.run();
                }).build());
        setButton(GuiButton.builder().material(Material.PAPER).name("&eAre you sure?").lore(description).slot(13).build());
        setButton(GuiButton.builder().material(Material.RED_TERRACOTTA).name("&c&lCancel").lore("&7Go back without changes.").slot(15)
                .onLeft(e -> {
                    if (decided) return;
                    decided = true;
                    close();
                    if (onCancel != null) onCancel.run();
                }).build());
        fillEmpty(GuiButton.filler(0, Material.BLACK_STAINED_GLASS_PANE));
    }
}
