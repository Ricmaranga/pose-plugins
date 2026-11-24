package it.bamboo.core.command;

import it.bamboo.core.text.Messages;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.logging.Level;

/**
 * A root command with sub-commands, automatic help, permission checks and tab completion.
 * <p>
 * Tab completion only suggests sub-commands the sender may use, and sub-command arguments only after the
 * permission check passes, so permissions never leak through suggestions.
 */
public final class BambooCommand implements TabExecutor {

    private final JavaPlugin plugin;
    private final String name;
    private final Messages messages;
    private final List<SubCommand> subs = new ArrayList<>();
    private Consumer<CommandContext> noArgs;
    private String helpPermission;

    public BambooCommand(JavaPlugin plugin, String name, Messages messages) {
        this.plugin = plugin;
        this.name = name;
        this.messages = messages;
    }

    public BambooCommand add(SubCommand sub) {
        subs.add(sub);
        return this;
    }

    /** What happens on {@code /name} with no arguments (default: help). */
    public BambooCommand onNoArgs(Consumer<CommandContext> action) {
        this.noArgs = action;
        return this;
    }

    /**
     * The usual {@code /name} with no arguments for player menus: players with {@code permission} get
     * {@code action}, other players {@code command.no-permission}, the console the help.
     */
    public BambooCommand onNoArgsPlayer(String permission, Consumer<Player> action) {
        return onNoArgs(ctx -> {
            Player p = ctx.player();
            if (p == null) sendHelp(ctx.sender(), ctx.label());
            else if (permission != null && !permission.isEmpty() && !p.hasPermission(permission)) ctx.reply("command.no-permission");
            else action.accept(p);
        });
    }

    public BambooCommand helpPermission(String permission) {
        this.helpPermission = permission;
        return this;
    }

    /** Binds to the command declared in plugin.yml. */
    public void register() {
        PluginCommand cmd = plugin.getCommand(name);
        if (cmd == null) {
            plugin.getLogger().severe("Command '" + name + "' is missing from plugin.yml.");
            return;
        }
        cmd.setExecutor(this);
        cmd.setTabCompleter(this);
    }

    public List<SubCommand> subCommands() {
        return List.copyOf(subs);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            if (noArgs != null) noArgs.accept(new CommandContext(plugin, sender, label, "", args, messages));
            else sendHelp(sender, label);
            return true;
        }
        if (args[0].equalsIgnoreCase("help") || args[0].equals("?")) {
            sendHelp(sender, label);
            return true;
        }
        SubCommand sub = find(args[0]);
        if (sub == null) {
            messages.send(sender, "command.unknown", "label", label);
            return true;
        }
        if (!hasPermission(sender, sub.permission())) {
            messages.send(sender, "command.no-permission");
            return true;
        }
        if (sub.playerOnly() && !(sender instanceof Player)) {
            messages.send(sender, "command.player-only");
            return true;
        }
        String[] rest = Arrays.copyOfRange(args, 1, args.length);
        if (rest.length < sub.minArgs()) {
            messages.send(sender, "command.usage", "usage", "/" + label + " " + sub.name() + " " + sub.usage());
            return true;
        }
        try {
            sub.execute(new CommandContext(plugin, sender, label, sub.name(), rest, messages));
        } catch (RuntimeException e) {
            plugin.getLogger().log(Level.SEVERE, "Error running /" + label + " " + String.join(" ", args), e);
            messages.send(sender, "command.error");
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            List<String> names = new ArrayList<>();
            names.add("help");
            for (SubCommand s : subs) if (hasPermission(sender, s.permission())) names.add(s.name());
            return filter(names, args[0]);
        }
        SubCommand sub = find(args[0]);
        if (sub == null || !hasPermission(sender, sub.permission())) return List.of();
        String[] rest = Arrays.copyOfRange(args, 1, args.length);
        try {
            return filter(sub.tabComplete(new CommandContext(plugin, sender, alias, sub.name(), rest, messages)), rest[rest.length - 1]);
        } catch (RuntimeException e) {
            return List.of();
        }
    }

    private SubCommand find(String label) {
        for (SubCommand s : subs) if (s.matches(label)) return s;
        return null;
    }

    private static boolean hasPermission(CommandSender sender, String permission) {
        return permission == null || permission.isEmpty() || sender.hasPermission(permission);
    }

    public void sendHelp(CommandSender sender, String label) {
        if (helpPermission != null && !sender.hasPermission(helpPermission)) {
            messages.send(sender, "command.no-permission");
            return;
        }
        messages.send(sender, "command.help-header", "plugin", plugin.getName(), "label", label);
        for (SubCommand s : subs) {
            if (!hasPermission(sender, s.permission())) continue;
            messages.send(sender, "command.help-line", "label", label, "command", s.name(),
                    "usage", s.usage(), "description", s.description());
        }
    }

    /** Case-insensitive prefix filter for suggestions. */
    public static List<String> filter(List<String> options, String input) {
        if (options == null) return List.of();
        String lower = input == null ? "" : input.toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        for (String o : options) if (o != null && o.toLowerCase(Locale.ROOT).startsWith(lower)) out.add(o);
        return out;
    }
}
