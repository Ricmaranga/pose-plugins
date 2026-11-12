package it.bamboo.core.command;

import java.util.List;

/**
 * One sub-command of a {@link BambooCommand}, e.g. {@code /spawners give}.
 * Permission, player-only and minimum-argument checks are done by BambooCommand before {@link #execute} runs.
 */
public abstract class SubCommand {

    private final String name;
    private final List<String> aliases;
    private final String permission;
    private final String usage;
    private final String description;
    private final boolean playerOnly;
    private final int minArgs;

    /**
     * @param permission null or empty for "everyone"
     * @param usage      arguments only, e.g. {@code "<player> <type> [level]"}
     * @param minArgs    arguments required after the sub-command name
     */
    protected SubCommand(String name, List<String> aliases, String permission, String usage, String description,
                         boolean playerOnly, int minArgs) {
        this.name = name;
        this.aliases = aliases == null ? List.of() : List.copyOf(aliases);
        this.permission = permission;
        this.usage = usage == null ? "" : usage;
        this.description = description == null ? "" : description;
        this.playerOnly = playerOnly;
        this.minArgs = minArgs;
    }

    public abstract void execute(CommandContext ctx);

    /** Suggestions for the argument at {@code ctx.args().length - 1}. */
    public List<String> tabComplete(CommandContext ctx) {
        return List.of();
    }

    public String name() {
        return name;
    }

    public List<String> aliases() {
        return aliases;
    }

    public String permission() {
        return permission;
    }

    public String usage() {
        return usage;
    }

    public String description() {
        return description;
    }

    public boolean playerOnly() {
        return playerOnly;
    }

    public int minArgs() {
        return minArgs;
    }

    public boolean matches(String label) {
        if (name.equalsIgnoreCase(label)) return true;
        for (String a : aliases) if (a.equalsIgnoreCase(label)) return true;
        return false;
    }
}
