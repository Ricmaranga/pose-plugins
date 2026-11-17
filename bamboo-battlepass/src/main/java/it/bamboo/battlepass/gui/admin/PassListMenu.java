package it.bamboo.battlepass.gui.admin;

import it.bamboo.battlepass.BambooBattlepass;
import it.bamboo.battlepass.gui.TrackMenu;
import it.bamboo.battlepass.model.Pass;
import it.bamboo.battlepass.storage.PassCodec;
import it.bamboo.battlepass.util.Dates;
import it.bamboo.core.gui.GuiButton;
import it.bamboo.core.gui.PaginatedGui;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

/** {@code /battlepass admin}: every pass. Click to edit its settings, right-click to edit its rewards. */
public final class PassListMenu extends PaginatedGui<BambooBattlepass, Pass> {

    public PassListMenu(BambooBattlepass plugin, Player viewer, int page) {
        super(plugin, viewer, "&4&lBattle passes", 6, page);
    }

    @Override
    protected List<Pass> entries() {
        return new ArrayList<>(plugin.passes().all());
    }

    @Override
    protected GuiButton entryButton(Pass pass, int slot) {
        Pass.Status status = pass.status(Instant.now());
        ZoneId zone = plugin.settings().zone();
        String id = pass.id();
        return GuiButton.builder().slot(slot).material(icon(status)).name(pass.name())
                .lore("&7Id: &f" + id,
                        "&7Status: " + statusText(status),
                        "&7Levels: &f" + pass.levels(),
                        "&7Start: &f" + orDash(Dates.format(pass.start(), zone)),
                        "&7End: &f" + orDash(Dates.format(pass.end(), zone)),
                        "",
                        "&a▶ Left-click: settings",
                        "&e▶ Right-click: rewards")
                .onLeft(e -> navigate(() -> new PassEditorMenu(plugin, viewer, id)))
                .onRight(e -> navigate(() -> TrackMenu.forEditor(plugin, viewer, id, 0)))
                .build();
    }

    @Override
    protected GuiButton emptyButton(int slot) {
        return GuiButton.builder().material(Material.BARRIER).name("&7No passes yet")
                .lore("&7Click the emerald to create one.").slot(slot).build();
    }

    @Override
    protected void decorate() {
        int size = inventory.getSize();
        setButton(GuiButton.closeButton(size - 9));
        setButton(GuiButton.builder().material(Material.EMERALD).name("&a+ Create a pass")
                .lore("&7Asks for an id in chat (a-z, 0-9, - and _).", "&7New passes start disabled.").slot(size - 1)
                .onClick(e -> create()).build());
    }

    private void create() {
        close();
        Prompts.ask(plugin, viewer, "admin.enter-id", input -> {
            String id = PassCodec.normalizeId(input);
            if (!Pass.isValidId(id)) {
                plugin.messages().send(viewer, "admin.invalid-id", "input", input);
            } else if (plugin.passes().get(id) != null) {
                plugin.messages().send(viewer, "admin.id-taken", "id", id);
            } else {
                plugin.passes().put(Pass.createDefault(id));
                plugin.messages().send(viewer, "admin.created", "id", id);
                new PassEditorMenu(plugin, viewer, id).open();
                return;
            }
            new PassListMenu(plugin, viewer, page).open();
        }, () -> new PassListMenu(plugin, viewer, page).open());
    }

    static Material icon(Pass.Status status) {
        return switch (status) {
            case ACTIVE -> Material.LIME_DYE;
            case UPCOMING -> Material.CLOCK;
            case ENDED -> Material.GRAY_DYE;
            case DISABLED -> Material.RED_DYE;
        };
    }

    static String statusText(Pass.Status status) {
        return switch (status) {
            case ACTIVE -> "&aActive";
            case UPCOMING -> "&eNot started yet";
            case ENDED -> "&7Ended";
            case DISABLED -> "&cDisabled";
        };
    }

    static String orDash(String s) {
        return s == null ? "-" : s;
    }
}
