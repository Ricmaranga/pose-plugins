package it.bamboo.battlepass.command;

import it.bamboo.battlepass.BambooBattlepass;
import it.bamboo.battlepass.gui.PassPickerMenu;
import it.bamboo.battlepass.gui.TrackMenu;
import it.bamboo.battlepass.gui.admin.PassListMenu;
import it.bamboo.battlepass.model.Lane;
import it.bamboo.battlepass.model.Pass;
import it.bamboo.battlepass.model.PassProgress;
import it.bamboo.battlepass.model.XpCurve;
import it.bamboo.core.command.BambooCommand;
import it.bamboo.core.command.CommandContext;
import it.bamboo.core.command.SubCommand;
import it.bamboo.core.util.Numbers;
import it.bamboo.core.util.Players;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.BiConsumer;

/**
 * {@code /battlepass} (aliases bp, pass). Without arguments it opens the open pass, or a picker when there are several.
 * Commands that take a player work for offline players too, so stores (Tebex) and quest plugins can call them from the
 * console. {@code [pass]} can be left out while exactly one pass is active.
 */
public final class BattlepassCommand {

    public static final String USE = "bbbattlepass.use";
    private static final String XP = "bbbattlepass.xp";
    private static final String PREMIUM = "bbbattlepass.give-premium";
    private static final String RESET = "bbbattlepass.reset";
    private static final String CHECK = "bbbattlepass.check";

    private final BambooBattlepass plugin;

    public BattlepassCommand(BambooBattlepass plugin) {
        this.plugin = plugin;
    }

    public void register() {
        BambooCommand cmd = new BambooCommand(plugin, "battlepass", plugin.messages());
        cmd.onNoArgs(ctx -> {
            Player p = ctx.player();
            if (p == null) cmd.sendHelp(ctx.sender(), ctx.label());
            else if (!p.hasPermission(USE)) ctx.reply("command.no-permission");
            else open(p, null);
        });

        cmd.add(new SubCommand("open", List.of(), USE, "<pass>", "Open a battle pass", true, 1) {
            @Override
            public void execute(CommandContext ctx) {
                open(ctx.player(), ctx.arg(0));
            }

            @Override
            public List<String> tabComplete(CommandContext ctx) {
                if (ctx.size() != 1) return List.of();
                List<String> ids = new ArrayList<>();
                for (Pass p : plugin.passes().visible(Instant.now())) ids.add(p.id());
                return ids;
            }
        });

        cmd.add(new SubCommand("admin", List.of("editor"), BambooBattlepass.ADMIN_PERMISSION, "", "Create and edit passes", true, 0) {
            @Override
            public void execute(CommandContext ctx) {
                new PassListMenu(plugin, ctx.player(), 0).open();
            }
        });

        cmd.add(new SubCommand("xp", List.of(), XP, "<give|take|set> <player> <amount> [pass]", "Change a player's XP", false, 3) {
            @Override
            public void execute(CommandContext ctx) {
                String action = ctx.arg(0).toLowerCase(Locale.ROOT);
                if (!action.equals("give") && !action.equals("take") && !action.equals("set")) {
                    ctx.reply("command.usage", "usage", "/" + ctx.label() + " xp " + usage());
                    return;
                }
                Long amount = Numbers.parseLong(ctx.arg(2));
                if (amount == null || amount < 0) {
                    ctx.reply("command.invalid-number", "input", ctx.arg(2));
                    return;
                }
                Pass pass = resolvePass(ctx.sender(), ctx.arg(3));
                if (pass == null) return;
                withPlayer(ctx, ctx.arg(1), (id, name) -> {
                    switch (action) {
                        case "give" -> plugin.progress().addXp(id, pass, amount);
                        case "take" -> plugin.progress().addXp(id, pass, -amount);
                        default -> plugin.progress().setXp(id, pass, amount);
                    }
                    PassProgress p = plugin.players().get(id).progress(pass.id());
                    XpCurve.Progress prog = plugin.progress().progress(pass, p);
                    ctx.reply("xp.changed", "player", name, "pass", pass.name(), "xp", Numbers.format(p.xp()), "level", prog.level());
                    if (Bukkit.getPlayer(id) == null) plugin.players().release(id);
                });
            }

            @Override
            public List<String> tabComplete(CommandContext ctx) {
                return switch (ctx.size()) {
                    case 1 -> List.of("give", "take", "set");
                    case 2 -> onlineNames();
                    case 3 -> List.of("100", "1000");
                    case 4 -> plugin.passes().ids();
                    default -> List.of();
                };
            }
        });

        cmd.add(new SubCommand("premium", List.of(), PREMIUM, "<player> <on|off> [pass]", "Give or remove premium", false, 2) {
            @Override
            public void execute(CommandContext ctx) {
                String state = ctx.arg(1).toLowerCase(Locale.ROOT);
                boolean on = state.equals("on") || state.equals("true") || state.equals("give");
                if (!on && !state.equals("off") && !state.equals("false") && !state.equals("remove")) {
                    ctx.reply("command.usage", "usage", "/" + ctx.label() + " premium " + usage());
                    return;
                }
                Pass pass = resolvePass(ctx.sender(), ctx.arg(2));
                if (pass == null) return;
                withPlayer(ctx, ctx.arg(0), (id, name) -> {
                    plugin.progress().setPremium(id, pass, on);
                    ctx.reply(on ? "premium.granted" : "premium.removed", "player", name, "pass", pass.name());
                    Player online = Bukkit.getPlayer(id);
                    if (on && online != null) plugin.messages().send(online, "premium.received", "pass", pass.name());
                });
            }

            @Override
            public List<String> tabComplete(CommandContext ctx) {
                return switch (ctx.size()) {
                    case 1 -> onlineNames();
                    case 2 -> List.of("on", "off");
                    case 3 -> plugin.passes().ids();
                    default -> List.of();
                };
            }
        });

        cmd.add(new SubCommand("reset", List.of(), RESET, "<player> [pass]", "Reset a player's XP and claims (keeps premium)", false, 1) {
            @Override
            public void execute(CommandContext ctx) {
                Pass pass = resolvePass(ctx.sender(), ctx.arg(1));
                if (pass == null) return;
                withPlayer(ctx, ctx.arg(0), (id, name) -> {
                    plugin.progress().reset(id, pass);
                    ctx.reply("reset.done", "player", name, "pass", pass.name());
                });
            }

            @Override
            public List<String> tabComplete(CommandContext ctx) {
                return ctx.size() == 1 ? onlineNames() : ctx.size() == 2 ? plugin.passes().ids() : List.of();
            }
        });

        cmd.add(new SubCommand("check", List.of("info"), CHECK, "<player> [pass]", "Show a player's progress", false, 1) {
            @Override
            public void execute(CommandContext ctx) {
                Pass pass = resolvePass(ctx.sender(), ctx.arg(1));
                if (pass == null) return;
                withPlayer(ctx, ctx.arg(0), (id, name) -> {
                    PassProgress p = plugin.players().get(id).progress(pass.id());
                    XpCurve.Progress prog = plugin.progress().progress(pass, p);
                    Player online = Bukkit.getPlayer(id);
                    boolean premium = online != null ? plugin.progress().hasPremium(online, pass, p) : p.premium();
                    ctx.reply("check.result", "player", name, "pass", pass.name(),
                            "level", prog.level(), "max_level", pass.levels(), "xp", Numbers.format(p.xp()),
                            "premium", premium ? "&ayes" : "&cno",
                            "claimed_free", p.claimed(Lane.FREE).size(), "claimed_premium", p.claimed(Lane.PREMIUM).size());
                    if (online == null) plugin.players().release(id);
                });
            }

            @Override
            public List<String> tabComplete(CommandContext ctx) {
                return ctx.size() == 1 ? onlineNames() : ctx.size() == 2 ? plugin.passes().ids() : List.of();
            }
        });

        cmd.add(new SubCommand("reload", List.of("rl"), BambooBattlepass.ADMIN_PERMISSION, "", "Reload config, menus, messages and passes", false, 0) {
            @Override
            public void execute(CommandContext ctx) {
                plugin.reloadAll();
                ctx.reply("admin.reloaded");
            }
        });

        cmd.register();
    }

    /** Opens a pass by id, or the only open pass, or the picker. */
    private void open(Player player, String passId) {
        Instant now = Instant.now();
        if (passId != null) {
            Pass pass = plugin.passes().get(passId);
            if (pass == null) plugin.messages().send(player, "pass.not-found", "input", passId);
            else if (!plugin.passes().isVisible(pass, now)) plugin.messages().send(player, "pass.not-available", "pass", pass.name());
            else TrackMenu.forPlayer(plugin, player, pass.id()).open();
            return;
        }
        List<Pass> open = plugin.passes().visible(now);
        if (open.isEmpty()) plugin.messages().send(player, "pass.none-open");
        else if (open.size() == 1) TrackMenu.forPlayer(plugin, player, open.get(0).id()).open();
        else new PassPickerMenu(plugin, player, 0).open();
    }

    /** The named pass, or the only active one; tells the sender why when there is none. */
    private Pass resolvePass(CommandSender sender, String id) {
        if (id != null) {
            Pass pass = plugin.passes().get(id);
            if (pass == null) plugin.messages().send(sender, "pass.not-found", "input", id);
            return pass;
        }
        List<Pass> active = plugin.passes().active(Instant.now());
        if (active.size() == 1) return active.get(0);
        if (active.isEmpty()) plugin.messages().send(sender, "pass.none-active");
        else plugin.messages().send(sender, "pass.specify", "passes", String.join(", ", active.stream().map(Pass::id).toList()));
        return null;
    }

    /** Resolves an online or offline player without blocking, then runs {@code action} on the main thread. */
    private void withPlayer(CommandContext ctx, String input, BiConsumer<UUID, String> action) {
        Players.resolveAsync(plugin, input, target -> {
            if (target == null || (!target.isOnline() && !target.hasPlayedBefore())) {
                ctx.reply("player-unknown", "input", input);
                return;
            }
            action.accept(target.getUniqueId(), nameOf(target, input));
        });
    }

    private static String nameOf(OfflinePlayer p, String fallback) {
        return p.getName() == null ? fallback : p.getName();
    }

    private static List<String> onlineNames() {
        List<String> names = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) names.add(p.getName());
        return names;
    }
}
