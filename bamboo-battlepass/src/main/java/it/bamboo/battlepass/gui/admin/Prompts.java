package it.bamboo.battlepass.gui.admin;

import it.bamboo.battlepass.BambooBattlepass;
import it.bamboo.core.BambooCore;
import org.bukkit.entity.Player;

import java.util.Locale;
import java.util.function.Consumer;

/** Chat prompts of the admin editor. Cancel word or timeout reopens the menu, so the admin is never left without one. */
final class Prompts {

    private Prompts() {
    }

    /** Asks with the text of {@code messageKey}; {@code reopen} runs on cancel or timeout. */
    static void ask(BambooBattlepass plugin, Player viewer, String messageKey, Consumer<String> onInput, Runnable reopen,
                    Object... placeholders) {
        String text = plugin.messages().get(messageKey, placeholders);
        BambooCore.get().chatInput().prompt(plugin, viewer, text, onInput, reopen);
    }

    /** Words that clear an optional value (date, name, permission). */
    static boolean isClear(String input) {
        String s = input.trim().toLowerCase(Locale.ROOT);
        return s.equals("none") || s.equals("clear") || s.equals("-") || s.equals("default");
    }
}
