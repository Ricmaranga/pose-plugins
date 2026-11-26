package it.bamboo.core.command;

import it.bamboo.core.plugin.BambooPlugin;

import java.util.List;
import java.util.Map;

/**
 * The standard {@code /<plugin> reload} (alias {@code rl}): {@link BambooPlugin#reloadChecked()}, then the plugin's
 * {@code admin.reloaded} message, or {@code admin.reload-error} for each file with a YAML error (nothing is reloaded
 * then). Override {@link #placeholders()} to add values to {@code admin.reloaded}.
 */
public class ReloadCommand extends SubCommand {

    private final BambooPlugin plugin;

    public ReloadCommand(BambooPlugin plugin, String permission, String description) {
        super("reload", List.of("rl"), permission, "", description, false, 0);
        this.plugin = plugin;
    }

    @Override
    public void execute(CommandContext ctx) {
        Map<String, String> broken = plugin.reloadChecked();
        if (broken.isEmpty()) ctx.reply("admin.reloaded", placeholders());
        else broken.forEach((file, error) -> ctx.reply("admin.reload-error", "file", file, "error", error));
    }

    /** {@code "key", value} pairs for the {@code admin.reloaded} message. */
    protected Object[] placeholders() {
        return new Object[0];
    }
}
