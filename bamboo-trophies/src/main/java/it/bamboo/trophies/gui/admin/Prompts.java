package it.bamboo.trophies.gui.admin;

import it.bamboo.core.gui.ConfirmGui;
import it.bamboo.trophies.BambooTrophies;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.UUID;

/** The purge confirmation, shared by the admin editor and {@code /trophies purge}. */
public final class Prompts {

    private Prompts() {
    }

    /** "Are you sure?" before wiping a player's unlocked and placed trophies. */
    public static void confirmPurge(BambooTrophies plugin, Player viewer, UUID target, String name) {
        List<String> description = List.of("&7This will permanently delete", "&7all unlocked and placed",
                "&7trophies for &e" + name + "&7.", "", "&c⚠ This action CANNOT be undone.");
        new ConfirmGui(plugin, viewer, "&4&lPurge: &r" + name + "?", description,
                () -> {
                    plugin.players().purge(target);
                    plugin.messages().send(viewer, "admin.purged", "player", name);
                },
                () -> plugin.messages().send(viewer, "admin.purge-cancelled")).open();
    }
}
