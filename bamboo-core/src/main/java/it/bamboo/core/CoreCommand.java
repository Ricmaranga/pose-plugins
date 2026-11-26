package it.bamboo.core;

import it.bamboo.core.command.CommandContext;
import it.bamboo.core.command.BambooCommand;
import it.bamboo.core.command.SubCommand;
import it.bamboo.core.config.FileWatcher;
import it.bamboo.core.compat.ServerVersion;
import it.bamboo.core.economy.Currency;
import it.bamboo.core.economy.builtin.PlaceholderCurrency;
import it.bamboo.core.plugin.BambooPlugin;
import it.bamboo.core.plugin.StartupMessage;
import it.bamboo.core.text.Text;
import it.bamboo.core.util.Numbers;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;

/** {@code /bbcore version | modules | currencies | testcurrency | reload}. */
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
        cmd.add(new SubCommand("testcurrency", List.of("ctest"), "bbcore.admin", "<currency>",
                "Give yourself 1 of a currency and take it back", true, 1) {
            @Override
            public void execute(CommandContext ctx) {
                testCurrency(ctx);
            }

            @Override
            public List<String> tabComplete(CommandContext ctx) {
                return ctx.size() == 1 ? new ArrayList<>(core.currencies().ids()) : List.of();
            }
        });
        cmd.add(new SubCommand("reload", List.of("rl"), "bbcore.admin", "[all]",
                "Reload bbCore's config; all: every Bamboo plugin too", false, 0) {
            @Override
            public void execute(CommandContext ctx) {
                String what = ctx.arg(0);
                if (what == null) {
                    if (reloadCore(ctx)) ctx.reply("core.reloaded");
                } else if (what.equalsIgnoreCase("all")) {
                    reloadEverything(ctx);
                } else {
                    ctx.reply("command.usage", "usage", "/" + ctx.label() + " reload [all]");
                }
            }

            @Override
            public List<String> tabComplete(CommandContext ctx) {
                return ctx.size() == 1 ? BambooCommand.filter(List.of("all"), ctx.arg(0)) : List.of();
            }
        });
        cmd.register();
    }

    /**
     * Reloads bbCore's own files, unless one has a YAML error (then nothing is reloaded).
     *
     * @return whether it reloaded
     */
    private boolean reloadCore(CommandContext ctx) {
        Map<String, String> broken = FileWatcher.yamlErrors(core.getDataFolder().toPath());
        if (!broken.isEmpty()) {
            broken.forEach((file, error) -> ctx.reply("admin.reload-error", "file", file, "error", error));
            return false;
        }
        core.reloadCore();
        return true;
    }

    /**
     * {@code /bbcore reload all}: bbCore first (the others use its currencies and settings), then every enabled
     * Bamboo plugin as its own {@code /<plugin> reload} would. A plugin with a broken file, or whose reload throws, is
     * reported and the others still reload.
     */
    private void reloadEverything(CommandContext ctx) {
        long start = System.nanoTime();
        int done = 0, failed = 0;
        ctx.reply("core.reload-all-start");
        Map<String, String> coreBroken = FileWatcher.yamlErrors(core.getDataFolder().toPath());
        if (coreBroken.isEmpty()) {
            try {
                core.reloadCore();
                ctx.reply("core.reload-all-ok", "plugin", core.getName(), "ms", millis(start));
                done++;
            } catch (RuntimeException | LinkageError e) {
                core.getLogger().log(Level.SEVERE, "Reload failed (/bbcore reload all)", e);
                ctx.reply("core.reload-all-failed", "plugin", core.getName(), "error", StartupMessage.describe(e));
                failed++;
            }
        } else {
            coreBroken.forEach((file, error) -> ctx.reply("core.reload-all-broken", "plugin", core.getName(), "file", file, "error", error));
            failed++;
        }
        for (BambooPlugin p : core.modules().all()) {
            long t = System.nanoTime();
            try {
                Map<String, String> broken = p.reloadChecked();
                if (broken.isEmpty()) {
                    ctx.reply("core.reload-all-ok", "plugin", p.getName(), "ms", millis(t));
                    done++;
                } else {
                    broken.forEach((file, error) -> ctx.reply("core.reload-all-broken", "plugin", p.getName(), "file", file, "error", error));
                    failed++;
                }
            } catch (RuntimeException | LinkageError e) {
                p.getLogger().log(Level.SEVERE, "Reload failed (/bbcore reload all)", e);
                ctx.reply("core.reload-all-failed", "plugin", p.getName(), "error", StartupMessage.describe(e));
                failed++;
            }
        }
        ctx.reply(failed == 0 ? "core.reload-all-done" : "core.reload-all-done-errors",
                "count", done, "failed", failed, "ms", millis(start));
    }

    private static long millis(long sinceNanos) {
        return Math.max(0, Math.round((System.nanoTime() - sinceNanos) / 1_000_000.0));
    }

    /**
     * Gives the admin 1 of the currency and takes it back, printing the balance after each step.
     * Why: a custom currency is only commands and a placeholder, and this shows a typo before a player pays with it.
     */
    private void testCurrency(CommandContext ctx) {
        Player p = ctx.player();
        Currency c = core.currencies().get(ctx.arg(0));
        if (c == null) {
            ctx.reply("core.currency-unknown", "id", ctx.arg(0));
            return;
        }
        if (!c.isAvailable()) {
            ctx.reply("core.currency-unavailable", "id", c.id());
            return;
        }
        double amount = 1;
        ctx.reply("core.currency-test-start", "id", c.id(), "amount", c.format(amount));
        if (c instanceof PlaceholderCurrency pc) {
            String raw = pc.rawBalance(p);
            Double parsed = PlaceholderCurrency.parseBalance(raw);
            ctx.reply("core.currency-test-placeholder", "placeholder", pc.settings().placeholder().replace("%", ""),
                    "raw", Text.strip(raw).replace("%", ""), "parsed", parsed == null ? "&cnot a number" : Numbers.format(parsed));
        }
        double before = c.balance(p);
        boolean gave = c.deposit(p, amount);
        double middle = c.balance(p);
        ctx.reply("core.currency-test-give", "result", gave ? "&aOK" : "&cFAILED",
                "before", Numbers.format(before), "after", Numbers.format(middle));
        boolean took = false;
        if (gave) {
            took = c.withdraw(p, amount);
            ctx.reply("core.currency-test-take", "result", took ? "&aOK" : "&cFAILED",
                    "before", Numbers.format(middle), "after", Numbers.format(c.balance(p)));
        }
        ctx.reply(gave && took ? "core.currency-test-ok" : "core.currency-test-failed");
    }
}
