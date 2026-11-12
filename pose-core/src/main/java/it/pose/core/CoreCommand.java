package it.pose.core;

import it.pose.core.command.CommandContext;
import it.pose.core.command.PoseCommand;
import it.pose.core.command.SubCommand;
import it.pose.core.compat.ServerVersion;
import it.pose.core.economy.Currency;
import it.pose.core.plugin.PosePlugin;

import java.util.List;

/** {@code /posecore version | modules | currencies | reload}. */
final class CoreCommand {

    private final PoseCore core;

    CoreCommand(PoseCore core) {
        this.core = core;
    }

    void register() {
        PoseCommand cmd = new PoseCommand(core, "posecore", core.messages()).helpPermission("posecore.admin");
        cmd.add(new SubCommand("version", List.of("v"), "posecore.admin", "", "Show versions", false, 0) {
            @Override
            public void execute(CommandContext ctx) {
                ctx.reply("core.version", "version", core.getDescription().getVersion(),
                        "api", PoseCore.API_VERSION, "server", ServerVersion.current().toString());
            }
        });
        cmd.add(new SubCommand("modules", List.of("plugins"), "posecore.admin", "", "List Pose plugins", false, 0) {
            @Override
            public void execute(CommandContext ctx) {
                List<PosePlugin> all = core.modules().all();
                ctx.reply("core.modules-header", "count", all.size());
                for (PosePlugin p : all) ctx.reply("core.modules-line", "name", p.getName(), "version", p.getDescription().getVersion());
            }
        });
        cmd.add(new SubCommand("currencies", List.of("eco"), "posecore.admin", "", "List currencies", false, 0) {
            @Override
            public void execute(CommandContext ctx) {
                List<Currency> all = core.currencies().all();
                ctx.reply("core.currencies-header", "count", all.size());
                for (Currency c : all) {
                    ctx.reply("core.currencies-line", "id", c.id(), "name", c.displayName(),
                            "status", c.isAvailable() ? "&aavailable" : "&cunavailable");
                }
            }
        });
        cmd.add(new SubCommand("reload", List.of("rl"), "posecore.admin", "", "Reload PoseCore config", false, 0) {
            @Override
            public void execute(CommandContext ctx) {
                core.reloadCore();
                ctx.reply("core.reloaded");
            }
        });
        cmd.register();
    }
}
