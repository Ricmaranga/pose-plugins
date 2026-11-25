package it.bamboo.polls;

import net.md_5.bungee.api.chat.BaseComponent;
import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.HoverEvent;
import net.md_5.bungee.api.chat.TextComponent;
import net.md_5.bungee.api.chat.hover.content.Text;
import org.bukkit.entity.Player;

import java.util.List;

/** Chat lines that run a command when clicked (announcements: "click to vote"). */
public final class Chat {

    private Chat() {
    }

    /**
     * @param lines   coloured lines (from {@code messages().lines(...)}); blank lines are not sent
     * @param command run when a line is clicked, e.g. {@code "/polls view 3"}
     * @param hover   coloured tooltip, or null
     */
    public static void send(Player player, List<String> lines, String command, String hover) {
        ClickEvent click = command == null ? null : new ClickEvent(ClickEvent.Action.RUN_COMMAND, command);
        HoverEvent tip = hover == null || hover.isBlank() ? null
                : new HoverEvent(HoverEvent.Action.SHOW_TEXT, new Text(TextComponent.fromLegacyText(hover)));
        for (String line : lines) {
            if (line == null || line.isBlank()) continue;
            BaseComponent[] parts = TextComponent.fromLegacyText(line);
            for (BaseComponent part : parts) {
                if (click != null) part.setClickEvent(click);
                if (tip != null) part.setHoverEvent(tip);
            }
            player.spigot().sendMessage(parts);
        }
    }
}
