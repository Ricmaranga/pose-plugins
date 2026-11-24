package it.bamboo.core.command;

import it.bamboo.core.BambooCore;
import it.bamboo.core.text.Messages;
import it.bamboo.core.util.Numbers;
import it.bamboo.core.util.Players;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.Arrays;
import java.util.function.Consumer;

/** Everything a sub-command needs: sender, label, arguments (without the sub-command name) and messages. */
public final class CommandContext {

    private final CommandSender sender;
    private final String label;
    private final String subLabel;
    private final String[] args;
    private final Messages messages;
    private final Plugin plugin;

    public CommandContext(CommandSender sender, String label, String subLabel, String[] args, Messages messages) {
        this(null, sender, label, subLabel, args, messages);
    }

    /** @param plugin the command's plugin, used to schedule lookups ({@link #knownPlayer}); null for bbCore */
    public CommandContext(Plugin plugin, CommandSender sender, String label, String subLabel, String[] args, Messages messages) {
        this.plugin = plugin;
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

    /**
     * Looks up a player by name or UUID without blocking (see {@link Players#resolveAsync}) and runs {@code then} on
     * the main thread, if the player is online or has played here before. Otherwise replies {@code player-unknown}.
     */
    public void knownPlayer(String nameOrUuid, Consumer<OfflinePlayer> then) {
        Plugin owner = plugin != null ? plugin : BambooCore.get();
        Players.resolveAsync(owner, nameOrUuid, target -> {
            if (Players.isKnown(target)) then.accept(target);
            else reply("player-unknown", "input", nameOrUuid);
        });
    }

    /** The player's name, or {@code fallback} for a player whose name the server doesn't know. */
    public static String nameOf(OfflinePlayer player, String fallback) {
        return player.getName() == null ? fallback : player.getName();
    }

    public Messages messages() {
        return messages;
    }

    public void reply(String key, Object... placeholders) {
        messages.send(sender, key, placeholders);
    }
}
