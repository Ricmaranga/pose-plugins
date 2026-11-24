package it.bamboo.core.command;

import it.bamboo.core.plugin.BambooPlugin;

import java.util.List;

/**
 * The standard {@code /<plugin> reload} (alias {@code rl}): {@link BambooPlugin#reloadAll()}, then the plugin's
 * {@code admin.reloaded} message. Override {@link #placeholders()} to add values to that message.
 */
public class ReloadCommand extends SubCommand {

    private final BambooPlugin plugin;

    public ReloadCommand(BambooPlugin plugin, String permission, String description) {
        super("reload", List.of("rl"), permission, "", description, false, 0);
        this.plugin = plugin;
    }

    @Override
    public void execute(CommandContext ctx) {
        plugin.reloadAll();
        ctx.reply("admin.reloaded", placeholders());
    }

    /** {@code "key", value} pairs for the {@code admin.reloaded} message. */
    protected Object[] placeholders() {
        return new Object[0];
    }
}
