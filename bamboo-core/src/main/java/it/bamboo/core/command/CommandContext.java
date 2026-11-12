package it.bamboo.core.command;

import it.bamboo.core.text.Messages;
import it.bamboo.core.util.Numbers;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.Arrays;

/** Everything a sub-command needs: sender, label, arguments (without the sub-command name) and messages. */
public final class CommandContext {

    private final CommandSender sender;
    private final String label;
    private final String subLabel;
    private final String[] args;
    private final Messages messages;

    public CommandContext(CommandSender sender, String label, String subLabel, String[] args, Messages messages) {
        this.sender = sender;
        this.label = label;
        this.subLabel = subLabel;
        this.args = args;
        this.messages = messages;
    }

    public CommandSender sender() {
        return sender;
    }

    /** @return the sender as a player, or null for console. */
    public Player player() {
        return sender instanceof Player p ? p : null;
    }

    public String label() {
        return label;
    }

    public String subLabel() {
        return subLabel;
    }

    public String[] args() {
        return args;
    }

    public int size() {
        return args.length;
    }

    public String arg(int index) {
        return index < args.length ? args[index] : null;
    }

    public String arg(int index, String def) {
        return index < args.length ? args[index] : def;
    }

    /** Arguments from {@code index} to the end joined with spaces (e.g. a name with spaces). */
    public String joined(int index) {
        if (index >= args.length) return "";
        return String.join(" ", Arrays.copyOfRange(args, index, args.length));
    }

    /**
     * @return the integer at {@code index}, {@code def} if absent; sends "invalid number" and returns null if malformed.
     */
    public Integer intArg(int index, Integer def) {
        String a = arg(index);
        if (a == null) return def;
        Integer v = Numbers.parseInt(a);
        if (v == null) messages.send(sender, "command.invalid-number", "input", a);
        return v;
    }

    public Messages messages() {
        return messages;
    }

    public void reply(String key, Object... placeholders) {
        messages.send(sender, key, placeholders);
    }
}
