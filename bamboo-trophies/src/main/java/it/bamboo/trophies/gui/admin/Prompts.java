package it.bamboo.trophies.gui.admin;

import it.bamboo.core.BambooCore;
import it.bamboo.core.gui.ConfirmGui;
import it.bamboo.trophies.BambooTrophies;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/** Shared bits of the admin editor: chat prompts that reopen the menu on cancel, and the purge confirmation. */
public final class Prompts {

    private Prompts() {
    }

    /**
     * Asks for chat input with the text of {@code messageKey} (null: no text, only bbCore's cancel hint).
     * Cancel word or timeout runs {@code reopen}, so the admin is never left without a menu.
     */
    static void ask(BambooTrophies plugin, Player viewer, String messageKey, Consumer<String> onInput, Runnable reopen) {
        String text = messageKey == null ? null : plugin.messages().get(messageKey);
        BambooCore.get().chatInput().prompt(plugin, viewer, text, onInput, reopen);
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
