package it.bamboo.casino.command;

import it.bamboo.casino.BambooCasino;
import it.bamboo.casino.Game;
import it.bamboo.casino.config.CasinoSettings;
import it.bamboo.casino.config.MachineStore;
import it.bamboo.casino.engine.plinko.PlinkoBoard;
import it.bamboo.casino.engine.slots.SlotMath;
import it.bamboo.casino.gui.Menus;
import it.bamboo.casino.live.LiveTable;
import it.bamboo.casino.stats.StatsStore;
import it.bamboo.core.command.BambooCommand;
import it.bamboo.core.command.CommandContext;
import it.bamboo.core.command.ReloadCommand;
import it.bamboo.core.command.SubCommand;
import it.bamboo.core.util.BlockPos;
import it.bamboo.core.util.Numbers;
import it.bamboo.core.util.Players;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.logging.Level;

/**
 * {@code /casino} (aliases casino, cas, gamble). Without arguments: the lobby (or the round the player left running).
 * {@code /casino <game>} opens a game directly.
 */
public final class CasinoCommand {

    private static final String STATS_OTHERS = "bbcasino.stats.others";
    private static final String LIVE_START = "bbcasino.live.start";
    private static final int TOP_SIZE = 10;

    private final BambooCasino plugin;

    public CasinoCommand(BambooCasino plugin) {
        this.plugin = plugin;
    }

    public void register() {
        BambooCommand cmd = new BambooCommand(plugin, "casino", plugin.messages());
        cmd.onNoArgsPlayer(BambooCasino.USE_PERMISSION, p -> Menus.lobby(plugin, p));

        for (Game game : Game.values()) {
            if (game == Game.SLOTS || game == Game.COINFLIP) continue;
            cmd.add(new SubCommand(game.id(), List.of(), BambooCasino.USE_PERMISSION, "", "Play " + plugin.tableName(game.id()), true, 0) {
                @Override
                public void execute(CommandContext ctx) {
                    Menus.open(plugin, ctx.player(), game, null);
                }
            });
        }
        cmd.add(new SubCommand("slots", List.of("slot"), BambooCasino.USE_PERMISSION, "[machine]", "Play the slot machines", true, 0) {
            @Override
            public void execute(CommandContext ctx) {
                Menus.open(plugin, ctx.player(), Game.SLOTS, ctx.arg(0));
            }

            @Override
            public List<String> tabComplete(CommandContext ctx) {
                return ctx.size() == 1 ? plugin.machines().ids() : List.of();
            }
        });
        cmd.add(new SubCommand("coinflip", List.of("cf"), BambooCasino.USE_PERMISSION, "[amount]", "Open coinflips, or create one", true, 0) {
            @Override
            public void execute(CommandContext ctx) {
                Player p = ctx.player();
                if (ctx.size() == 0) {
                    Menus.open(plugin, p, Game.COINFLIP, null);
                    return;
                }
                if (!p.hasPermission(Game.COINFLIP.permission())) {
                    ctx.reply("command.no-permission");
                    return;
                }
                Double amount = Numbers.parseDouble(ctx.arg(0));
                if (amount == null || amount <= 0) ctx.reply("command.invalid-number", "input", ctx.arg(0));
                else plugin.coinflips().create(p, amount);
            }
        });

        cmd.add(new SubCommand("live", List.of(), BambooCasino.USE_PERMISSION, "<wheel|crash> [start [seconds]|cancel]",
                "Join a live round; admins start or cancel one", false, 1) {
            @Override
            public void execute(CommandContext ctx) {
                Game game = Game.parse(ctx.arg(0));
                LiveTable t = game == null ? null : plugin.live().table(game);
                if (t == null) {
                    ctx.reply("live.unknown", "input", ctx.arg(0));
                    return;
                }
                String action = ctx.arg(1);
                if (action == null) {
                    if (ctx.player() == null) ctx.reply("command.usage", "usage", "/" + ctx.label() + " live " + usage());
                    else if (!t.isOpen()) ctx.reply("live.not-live", "game", t.name());
                    else Menus.open(plugin, ctx.player(), game, null);
                    return;
                }
                if (!ctx.sender().hasPermission(LIVE_START)) {
                    ctx.reply("command.no-permission");
                    return;
                }
                switch (action.toLowerCase(Locale.ROOT)) {
                    case "start" -> {
                        Integer seconds = ctx.intArg(2, t.live().eventSeconds());
                        if (seconds == null) return;
                        seconds = Math.max(5, Math.min(600, seconds));
                        if (!t.betting().enabled()) ctx.reply("game.disabled", "game", t.name());
                        else if (t.startEvent(seconds)) ctx.reply("live.started", "game", t.name(), "seconds", seconds);
                        else ctx.reply("live.busy", "game", t.name());
                    }
                    case "cancel" -> {
                        int n = t.cancel();
                        if (n < 0) ctx.reply("live.nothing-to-cancel", "game", t.name());
                        else ctx.reply("live.cancel-done", "game", t.name(), "count", n);
                    }
                    default -> ctx.reply("command.usage", "usage", "/" + ctx.label() + " live " + usage());
                }
            }

            @Override
            public List<String> tabComplete(CommandContext ctx) {
                if (ctx.size() == 1) return List.of("wheel", "crash");
                if (!ctx.sender().hasPermission(LIVE_START)) return List.of();
                if (ctx.size() == 2) return List.of("start", "cancel");
                if (ctx.size() == 3 && "start".equalsIgnoreCase(ctx.arg(1))) return List.of("30", "60");
                return List.of();
            }
        });

        cmd.add(new SubCommand("stats", List.of(), BambooCasino.USE_PERMISSION, "[player]", "Your casino stats", false, 0) {
            @Override
            public void execute(CommandContext ctx) {
                if (ctx.size() == 0) {
                    if (ctx.player() == null) {
                        ctx.reply("command.usage", "usage", "/" + ctx.label() + " stats <player>");
                        return;
                    }
                    stats(ctx.sender(), ctx.player().getUniqueId(), ctx.player().getName());
                    return;
                }
                if (!ctx.sender().hasPermission(STATS_OTHERS)) {
                    ctx.reply("command.no-permission");
                    return;
                }
                String input = ctx.arg(0);
                ctx.knownPlayer(input, target -> stats(ctx.sender(), target.getUniqueId(), CommandContext.nameOf(target, input)));
            }

            @Override
            public List<String> tabComplete(CommandContext ctx) {
                return ctx.size() == 1 && ctx.sender().hasPermission(STATS_OTHERS) ? Players.onlineNames() : List.of();
            }
        });

        cmd.add(new SubCommand("top", List.of("leaderboard"), BambooCasino.USE_PERMISSION, "[profit|wagered|biggest]", "Top players", false, 0) {
            @Override
            public void execute(CommandContext ctx) {
                StatsStore.Board board = StatsStore.Board.parse(ctx.arg(0));
                if (board == null) {
                    ctx.reply("command.usage", "usage", "/" + ctx.label() + " top " + usage());
                    return;
                }
                String cur = plugin.settings().leaderboardCurrency();
                whenDone(plugin.stats().top(board, cur, TOP_SIZE), ctx.sender(), rows -> {
                    ctx.reply("top.header", "board", plugin.messages().raw("top.boards." + board.name().toLowerCase(Locale.ROOT), board.name()));
                    if (rows.isEmpty()) ctx.reply("top.empty");
                    int rank = 1;
                    for (StatsStore.Entry e : rows) {
                        ctx.reply("top.line", "rank", rank++, "player", e.name(), "value", plugin.bank().format(cur, e.value()));
                    }
                });
            }

            @Override
            public List<String> tabComplete(CommandContext ctx) {
                return ctx.size() == 1 ? List.of("profit", "wagered", "biggest") : List.of();
            }
        });

        cmd.add(new SubCommand("jackpot", List.of("jackpots"), BambooCasino.USE_PERMISSION, "[machine] [amount]", "Show (or, as admin, set) jackpots", false, 0) {
            @Override
            public void execute(CommandContext ctx) {
                if (ctx.size() >= 2) {
                    if (!ctx.sender().hasPermission(BambooCasino.ADMIN_PERMISSION)) {
                        ctx.reply("command.no-permission");
                        return;
                    }
                    MachineStore.Machine m = plugin.machines().get(ctx.arg(0));
                    Double amount = Numbers.parseDouble(ctx.arg(1));
                    if (m == null || m.engine().jackpot() == null) ctx.reply("jackpot.no-jackpot", "input", ctx.arg(0));
                    else if (amount == null || amount < 0) ctx.reply("command.invalid-number", "input", ctx.arg(1));
                    else {
                        plugin.jackpots().set(m.id(), amount);
                        ctx.reply("jackpot.set", "machine", m.name(), "amount", plugin.bank().format(m.settings().currency(), amount));
                    }
                    return;
                }
                boolean any = false;
                for (MachineStore.Machine m : plugin.machines().all()) {
                    if (m.engine().jackpot() == null || (ctx.size() == 1 && !m.id().equalsIgnoreCase(ctx.arg(0)))) continue;
                    any = true;
                    double pool = plugin.jackpots().pool(m.id(), m.engine().jackpot().seed());
                    ctx.reply("jackpot.line", "machine", m.name(), "amount", plugin.bank().format(m.settings().currency(), pool));
                }
                if (!any) ctx.reply("jackpot.none");
            }

            @Override
            public List<String> tabComplete(CommandContext ctx) {
                if (ctx.size() != 1) return List.of();
                List<String> ids = new ArrayList<>();
                for (MachineStore.Machine m : plugin.machines().all()) if (m.engine().jackpot() != null) ids.add(m.id());
                return ids;
            }
        });

        cmd.add(new SubCommand("rtp", List.of("odds"), BambooCasino.ADMIN_PERMISSION, "", "Theoretical return of every game", false, 0) {
            @Override
            public void execute(CommandContext ctx) {
                rtp(ctx);
            }
        });

        cmd.add(new SubCommand("house", List.of(), BambooCasino.ADMIN_PERMISSION, "", "What every game took and paid", false, 0) {
            @Override
            public void execute(CommandContext ctx) {
                whenDone(plugin.stats().house(), ctx.sender(), rows -> {
                    ctx.reply("house.header");
                    if (rows.isEmpty()) ctx.reply("top.empty");
                    for (StatsStore.Row r : rows) {
                        double back = r.wagered() <= 0 ? 0 : r.won() / r.wagered() * 100;
                        ctx.reply("house.line", "game", plugin.tableName(r.table()), "plays", Numbers.format(r.plays()),
                                "wagered", plugin.bank().format(r.currency(), r.wagered()),
                                "profit", plugin.bank().format(r.currency(), r.wagered() - r.won()), "rtp", Numbers.format(back));
                    }
                });
            }
        });

        cmd.add(new SubCommand("link", List.of(), BambooCasino.ADMIN_PERMISSION, "<game|slots:machine>", "Make the block you look at open a game", true, 1) {
            @Override
            public void execute(CommandContext ctx) {
                String target = ctx.arg(0).toLowerCase(Locale.ROOT);
                if (!validTarget(target)) {
                    ctx.reply("link.invalid", "input", target);
                    return;
                }
                Block b = ctx.player().getTargetBlockExact(6);
                if (b == null || b.getType().isAir()) {
                    ctx.reply("link.no-block");
                    return;
                }
                plugin.links().set(BlockPos.of(b), target);
                ctx.reply("link.done", "target", target, "block", b.getType().name().toLowerCase(Locale.ROOT));
            }

            @Override
            public List<String> tabComplete(CommandContext ctx) {
                if (ctx.size() != 1) return List.of();
                List<String> out = new ArrayList<>();
                for (Game g : Game.values()) out.add(g.id());
                for (String id : plugin.machines().ids()) out.add("slots:" + id);
                return out;
            }
        });

        cmd.add(new SubCommand("unlink", List.of(), BambooCasino.ADMIN_PERMISSION, "", "Remove the game from the block you look at", true, 0) {
            @Override
            public void execute(CommandContext ctx) {
                Block b = ctx.player().getTargetBlockExact(6);
                String old = b == null ? null : plugin.links().remove(BlockPos.of(b));
                if (old == null) ctx.reply("link.not-linked");
                else ctx.reply("link.removed", "target", old);
            }
        });

        cmd.add(new ReloadCommand(plugin, BambooCasino.ADMIN_PERMISSION, "Reload config, slots, menus and messages") {
            @Override
            protected Object[] placeholders() {
                return new Object[]{"machines", plugin.machines().all().size()};
            }
        });

        cmd.register();
    }

    private boolean validTarget(String target) {
        int colon = target.indexOf(':');
        Game g = Game.parse(colon > 0 ? target.substring(0, colon) : target);
        if (g == null) return false;
        if (colon > 0) return g == Game.SLOTS && plugin.machines().get(target.substring(colon + 1)) != null;
        return true;
    }

    private void stats(CommandSender to, java.util.UUID id, String name) {
        whenDone(plugin.stats().rows(id), to, rows -> {
            plugin.messages().send(to, "stats.header", "player", name);
            if (rows.isEmpty()) plugin.messages().send(to, "stats.empty");
            for (StatsStore.Row r : rows) {
                plugin.messages().send(to, "stats.line", "game", plugin.tableName(r.table()), "plays", Numbers.format(r.plays()),
                        "wins", Numbers.format(r.wins()), "wagered", plugin.bank().format(r.currency(), r.wagered()),
                        "profit", (r.profit() >= 0 ? "&a" : "&c") + plugin.bank().format(r.currency(), r.profit()),
                        "biggest", plugin.bank().format(r.currency(), r.biggest()));
            }
        });
    }

    private void rtp(CommandContext ctx) {
        CasinoSettings s = plugin.settings();
        ctx.reply("rtp.header");
        line(ctx, Game.BLACKJACK.id(), "~99.5", "rtp.note-blackjack");
        line(ctx, Game.ROULETTE.id(), Numbers.format(s.roulette().rtp() * 100), "");
        // 8-deck Punto Banco outcome probabilities.
        double pBanker = 0.458597, pPlayer = 0.446247, pTie = 0.095156;
        double push = s.baccarat().tiePushes() ? pTie : 0;
        String bac = plugin.tableName(Game.BACCARAT.id());
        ctx.reply("rtp.line", "game", bac + " &8(banker)", "rtp", Numbers.format((pBanker * (1 + s.baccarat().bankerPays()) + push) * 100), "note", "");
        ctx.reply("rtp.line", "game", bac + " &8(player)", "rtp", Numbers.format((pPlayer * 2 + push) * 100), "note", "");
        ctx.reply("rtp.line", "game", bac + " &8(tie)", "rtp", Numbers.format(pTie * (1 + s.baccarat().tiePays()) * 100), "note", "");
        line(ctx, Game.CRASH.id(), Numbers.format((1 - s.crash().houseEdge()) * 100), "");
        line(ctx, Game.WHEEL.id(), Numbers.format(s.wheel().rtp() * 100), "");
        for (PlinkoBoard b : s.plinko().values()) {
            ctx.reply("rtp.line", "game", plugin.tableName(Game.PLINKO.id()) + " &8(" + b.name() + "&8)", "rtp", Numbers.format(b.rtp() * 100), "note", "");
        }
        line(ctx, Game.COINFLIP.id(), Numbers.format((1 - s.coinflip().tax()) * 100), "");
        for (MachineStore.Machine m : plugin.machines().all()) {
            SlotMath.Report r = SlotMath.analyse(m.engine());
            String note = m.engine().jackpot() == null ? "" : plugin.messages().get("rtp.note-jackpot",
                    "contribution", Numbers.format(m.engine().jackpot().contribution() * 100),
                    "spins", Numbers.format(Math.round(r.spinsPerJackpot())));
            ctx.reply("rtp.line", "game", m.name(), "rtp", Numbers.format(r.rtp() * 100), "note", note);
        }
    }

    private void line(CommandContext ctx, String game, String rtp, String noteKey) {
        ctx.reply("rtp.line", "game", plugin.tableName(game), "rtp", rtp, "note", noteKey.isEmpty() ? "" : plugin.messages().get(noteKey));
    }

    /** Runs {@code then} on the main thread with the result of a database query; logs and reports failures. */
    private <T> void whenDone(java.util.concurrent.CompletableFuture<T> future, CommandSender to, Consumer<T> then) {
        future.whenComplete((result, error) -> plugin.tasks().sync(() -> {
            if (error != null) {
                plugin.getLogger().log(Level.WARNING, "Casino stats query failed", error);
                plugin.messages().send(to, "command.error");
            } else {
                then.accept(result);
            }
        }));
    }
}
