package it.bamboo.core;

import it.bamboo.core.command.CommandContext;
import it.bamboo.core.command.BambooCommand;
import it.bamboo.core.command.SubCommand;
import it.bamboo.core.compat.ServerVersion;
import it.bamboo.core.economy.Currency;
import it.bamboo.core.plugin.BambooPlugin;

import java.util.List;

/** {@code /bbcore version | modules | currencies | reload}. */
final class CoreCommand {

    private final BambooCore core;

    CoreCommand(BambooCore core) {
        this.core = core;
    }

    void register() {
        BambooCommand cmd = new BambooCommand(core, "bbcore", core.messages()).helpPermission("bbcore.admin");
        cmd.add(new SubCommand("version", List.of("v"), "bbcore.admin", "", "Show versions", false, 0) {
            @Override
            public void execute(CommandContext ctx) {
                ctx.reply("core.version", "version", core.getDescription().getVersion(),
                        "api", BambooCore.API_VERSION, "server", ServerVersion.current().toString());
            }
        });
        cmd.add(new SubCommand("modules", List.of("plugins"), "bbcore.admin", "", "List Bamboo plugins", false, 0) {
            @Override
            public void execute(CommandContext ctx) {
                List<BambooPlugin> all = core.modules().all();
                ctx.reply("core.modules-header", "count", all.size());
                for (BambooPlugin p : all) ctx.reply("core.modules-line", "name", p.getName(), "version", p.getDescription().getVersion());
            }
        });
        cmd.add(new SubCommand("currencies", List.of("eco"), "bbcore.admin", "", "List currencies", false, 0) {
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
        cmd.add(new SubCommand("reload", List.of("rl"), "bbcore.admin", "", "Reload bbCore config", false, 0) {
            @Override
            public void execute(CommandContext ctx) {
                core.reloadCore();
                ctx.reply("core.reloaded");
            }
        });
        cmd.register();
    }
}
