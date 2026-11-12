package it.bamboo.trophies.command;

import it.bamboo.core.command.BambooCommand;
import it.bamboo.core.command.CommandContext;
import it.bamboo.core.command.SubCommand;
import it.bamboo.core.util.Players;
import it.bamboo.trophies.BambooTrophies;
import it.bamboo.trophies.gui.ShowcaseMenu;
import it.bamboo.trophies.gui.admin.AdminMenu;
import it.bamboo.trophies.gui.admin.Prompts;
import it.bamboo.trophies.model.PlayerTrophyData;
import it.bamboo.trophies.model.Trophy;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * {@code /trophies} (aliases trophy, tr, trofei). Without arguments it opens your showcase.
 */
public final class TrophiesCommand {

    private static final String USE = "bbtrophies.use";
    private static final String VIEW_OTHERS = "bbtrophies.viewothers";
    private static final String UNLOCK = "bbtrophies.unlock";
    private static final String GIVE = "bbtrophies.give";

    private final BambooTrophies plugin;

    public TrophiesCommand(BambooTrophies plugin) {
        this.plugin = plugin;
    }

    public void register() {
        BambooCommand cmd = new BambooCommand(plugin, "trophies", plugin.messages());
        cmd.onNoArgs(ctx -> {
            Player p = ctx.player();
            if (p == null) cmd.sendHelp(ctx.sender(), ctx.label());
            else if (!p.hasPermission(USE)) ctx.reply("command.no-permission");
            else new ShowcaseMenu(plugin, p).open();
        });

        cmd.add(new SubCommand("admin", List.of("editor"), BambooTrophies.ADMIN_PERMISSION, "", "Open the admin panel", true, 0) {
            @Override
            public void execute(CommandContext ctx) {
                new AdminMenu(plugin, ctx.player()).open();
            }
        });

        cmd.add(new SubCommand("player", List.of("view"), VIEW_OTHERS, "<name>", "View a player's showcase", true, 1) {
            @Override
            public void execute(CommandContext ctx) {
                Player target = Bukkit.getPlayerExact(ctx.arg(0));
                if (target == null) {
                    ctx.reply("player-not-found", "input", ctx.arg(0));
                    return;
                }
                new ShowcaseMenu(plugin, ctx.player(), target.getUniqueId()).open();
            }

            @Override
            public List<String> tabComplete(CommandContext ctx) {
                return ctx.size() == 1 ? onlineNames() : List.of();
            }
        });

        cmd.add(new SubCommand("unlock", List.of(), UNLOCK, "<player> <trophy_id>", "Unlock a trophy for a player", false, 2) {
            @Override
            public void execute(CommandContext ctx) {
                Player target = Bukkit.getPlayerExact(ctx.arg(0));
                if (target == null) {
                    ctx.reply("player-not-found", "input", ctx.arg(0));
                    return;
                }
                Trophy trophy = plugin.trophies().get(ctx.arg(1));
                if (trophy == null) {
                    ctx.reply("trophy.not-found");
                    return;
                }
                PlayerTrophyData data = plugin.players().get(target.getUniqueId());
                if (!data.unlock(trophy.id())) {
                    ctx.reply("unlock.already", "player", target.getName(), "name", trophy.name());
                    return;
                }
                plugin.players().save(target.getUniqueId());
                ctx.reply("unlock.success", "name", trophy.name(), "player", target.getName());
                plugin.messages().send(target, "trophy.unlocked", "name", trophy.name());
            }

            @Override
            public List<String> tabComplete(CommandContext ctx) {
                return playerThenTrophy(ctx);
            }
        });

        cmd.add(new SubCommand("give", List.of(), GIVE, "<player> <trophy_id>", "Give a trophy item (also unlocks it)", false, 2) {
            @Override
            public void execute(CommandContext ctx) {
                Player target = Bukkit.getPlayerExact(ctx.arg(0));
                if (target == null) {
                    ctx.reply("player-not-found", "input", ctx.arg(0));
                    return;
                }
                Trophy trophy = plugin.trophies().get(ctx.arg(1));
                if (trophy == null) {
                    ctx.reply("trophy.not-found");
                    return;
                }
                PlayerTrophyData data = plugin.players().get(target.getUniqueId());
                boolean newlyUnlocked = data.unlock(trophy.id());
                if (newlyUnlocked) plugin.players().save(target.getUniqueId());
                ItemStack item = plugin.items().create(trophy);
                if (Players.giveOrDrop(target, item, 1) > 0) plugin.messages().send(target, "trophy.dropped");
                ctx.reply("give.success", "name", trophy.name(), "player", target.getName());
                plugin.messages().send(target, "trophy.received", "name", trophy.name());
                if (newlyUnlocked) plugin.messages().send(target, "trophy.unlocked", "name", trophy.name());
            }

            @Override
            public List<String> tabComplete(CommandContext ctx) {
                return playerThenTrophy(ctx);
            }
        });

        cmd.add(new SubCommand("purge", List.of(), BambooTrophies.ADMIN_PERMISSION, "<player>", "Wipe a player's trophies", true, 1) {
            @Override
            public void execute(CommandContext ctx) {
                Player viewer = ctx.player();
                String input = ctx.arg(0);
                Players.resolveAsync(plugin, input, target -> {
                    if (!viewer.isOnline()) return;
                    if (target == null || (!target.isOnline() && !target.hasPlayedBefore())) {
                        plugin.messages().send(viewer, "player-unknown", "input", input);
                        return;
                    }
                    String name = target.getName() == null ? input : target.getName();
                    Prompts.confirmPurge(plugin, viewer, target.getUniqueId(), name);
                });
            }

            @Override
            public List<String> tabComplete(CommandContext ctx) {
                return ctx.size() == 1 ? onlineNames() : List.of();
            }
        });

        cmd.add(new SubCommand("reload", List.of("rl"), BambooTrophies.ADMIN_PERMISSION, "", "Reload config, messages and trophies", false, 0) {
            @Override
            public void execute(CommandContext ctx) {
                plugin.reloadAll();
                ctx.reply("admin.reloaded");
            }
        });

        cmd.register();
    }

    private List<String> playerThenTrophy(CommandContext ctx) {
        if (ctx.size() == 1) return onlineNames();
        if (ctx.size() == 2) return plugin.trophies().ids();
        return List.of();
    }

    private static List<String> onlineNames() {
        List<String> names = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) names.add(p.getName());
        return names;
    }
}
