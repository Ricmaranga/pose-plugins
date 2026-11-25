package it.bamboo.polls.command;

import it.bamboo.core.command.BambooCommand;
import it.bamboo.core.command.CommandContext;
import it.bamboo.core.command.ReloadCommand;
import it.bamboo.core.command.SubCommand;
import it.bamboo.polls.BambooPolls;
import it.bamboo.polls.Chat;
import it.bamboo.polls.TimeText;
import it.bamboo.polls.gui.PollEditMenu;
import it.bamboo.polls.gui.PollListMenu;
import it.bamboo.polls.gui.PollMenu;
import it.bamboo.polls.poll.Poll;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** {@code /polls} (aliases poll, survey). Without arguments: the list of polls. */
public final class PollsCommand {

    private final BambooPolls plugin;

    public PollsCommand(BambooPolls plugin) {
        this.plugin = plugin;
    }

    public void register() {
        BambooCommand cmd = new BambooCommand(plugin, "polls", plugin.messages());
        cmd.onNoArgsPlayer(BambooPolls.USE_PERMISSION, p -> new PollListMenu(plugin, p).open());

        cmd.add(new SubCommand("view", List.of("open"), BambooPolls.USE_PERMISSION, "<poll>", "Open a poll", true, 1) {
            @Override
            public void execute(CommandContext ctx) {
                Poll p = find(ctx, ctx.arg(0));
                if (p != null) new PollMenu(plugin, ctx.player(), p.id()).open();
            }

            @Override
            public List<String> tabComplete(CommandContext ctx) {
                return ctx.size() == 1 ? ids(ctx.sender(), false) : List.of();
            }
        });
        cmd.add(new SubCommand("vote", List.of(), BambooPolls.VOTE_PERMISSION, "<poll> <option> [option...]", "Vote from chat", true, 2) {
            @Override
            public void execute(CommandContext ctx) {
                Poll p = find(ctx, ctx.arg(0));
                if (p == null) return;
                List<Integer> picks = new ArrayList<>();
                for (int i = 1; i < ctx.size(); i++) {
                    Integer n = ctx.intArg(i, null);
                    if (n == null) return; // intArg already said it isn't a number
                    picks.add(n - 1);
                }
                plugin.service().vote(ctx.player(), p, picks);
            }

            @Override
            public List<String> tabComplete(CommandContext ctx) {
                if (ctx.size() == 1) return ids(ctx.sender(), true);
                Poll p = poll(ctx.arg(0));
                List<String> out = new ArrayList<>();
                if (p != null) for (int i = 1; i <= p.options().size(); i++) out.add(String.valueOf(i));
                return out;
            }
        });
        cmd.add(new SubCommand("results", List.of(), BambooPolls.USE_PERMISSION, "<poll>", "A poll's results in chat", false, 1) {
            @Override
            public void execute(CommandContext ctx) {
                Poll p = find(ctx, ctx.arg(0));
                if (p != null) printResults(ctx.sender(), p);
            }

            @Override
            public List<String> tabComplete(CommandContext ctx) {
                return ctx.size() == 1 ? ids(ctx.sender(), false) : List.of();
            }
        });
        cmd.add(new SubCommand("list", List.of(), BambooPolls.USE_PERMISSION, "", "The open polls, in chat", false, 0) {
            @Override
            public void execute(CommandContext ctx) {
                printOpen(ctx.sender());
            }
        });

        cmd.add(new SubCommand("create", List.of("new"), BambooPolls.ADMIN_PERMISSION, "<question>", "Create a poll (then add the options)", false, 1) {
            @Override
            public void execute(CommandContext ctx) {
                Poll p = plugin.service().create(ctx.sender(), ctx.joined(0));
                ctx.reply("poll.created", "id", p.id());
                if (ctx.player() != null) new PollEditMenu(plugin, ctx.player(), p.id()).open();
            }
        });
        cmd.add(new SubCommand("edit", List.of(), BambooPolls.ADMIN_PERMISSION, "<poll>", "Open a poll's editor", true, 1) {
            @Override
            public void execute(CommandContext ctx) {
                Poll p = find(ctx, ctx.arg(0));
                if (p != null) new PollEditMenu(plugin, ctx.player(), p.id()).open();
            }

            @Override
            public List<String> tabComplete(CommandContext ctx) {
                return ctx.size() == 1 ? ids(ctx.sender(), false) : List.of();
            }
        });
        cmd.add(new SubCommand("option", List.of(), BambooPolls.ADMIN_PERMISSION, "<poll> add <text>", "Add an option to a draft", false, 3) {
            @Override
            public void execute(CommandContext ctx) {
                Poll p = find(ctx, ctx.arg(0));
                if (p == null) return;
                if (!"add".equalsIgnoreCase(ctx.arg(1))) {
                    ctx.reply("command.usage", "usage", "/" + ctx.label() + " option " + usage());
                    return;
                }
                if (!p.editable()) ctx.reply("poll.not-draft", "id", p.id());
                else if (!p.addOption(ctx.joined(2), "", plugin.settings().maxOptions())) ctx.reply("poll.option-max", "max", plugin.settings().maxOptions());
                else {
                    plugin.service().changed(p);
                    ctx.reply("poll.option-added", "id", p.id(), "n", p.options().size());
                }
            }

            @Override
            public List<String> tabComplete(CommandContext ctx) {
                return ctx.size() == 1 ? ids(ctx.sender(), false) : ctx.size() == 2 ? List.of("add") : List.of();
            }
        });
        cmd.add(lifecycle("start", "Start a draft and announce it", (ctx, p) -> plugin.service().start(ctx.sender(), p)));
        cmd.add(lifecycle("end", "End an open poll now", (ctx, p) -> plugin.service().end(ctx.sender(), p)));
        cmd.add(lifecycle("delete", "Delete a poll and its votes", (ctx, p) -> {
            plugin.service().delete(p);
            ctx.reply("poll.deleted", "id", p.id());
        }));
        cmd.add(lifecycle("voters", "Who voted what (polls showing voters only)", (ctx, p) -> printVoters(ctx.sender(), p)));
        cmd.add(new ReloadCommand(plugin, BambooPolls.ADMIN_PERMISSION, "Reload config.yml, gui.yml and messages.yml"));
        cmd.register();
    }

    private SubCommand lifecycle(String name, String description, java.util.function.BiConsumer<CommandContext, Poll> action) {
        return new SubCommand(name, List.of(), BambooPolls.ADMIN_PERMISSION, "<poll>", description, false, 1) {
            @Override
            public void execute(CommandContext ctx) {
                Poll p = find(ctx, ctx.arg(0));
                if (p != null) action.accept(ctx, p);
            }

            @Override
            public List<String> tabComplete(CommandContext ctx) {
                return ctx.size() == 1 ? ids(ctx.sender(), false) : List.of();
            }
        };
    }

    // ------------------------------------------------------------------ helpers

    private Poll poll(String input) {
        if (input == null) return null;
        String t = input.trim();
        if (t.startsWith("#")) t = t.substring(1);
        try {
            return plugin.store().get(Integer.parseInt(t));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** The poll typed, or null (the sender was told). Drafts only for admins. */
    private Poll find(CommandContext ctx, String input) {
        Poll p = poll(input);
        if (p == null || (p.status() == Poll.Status.DRAFT && !ctx.sender().hasPermission(BambooPolls.ADMIN_PERMISSION))) {
            ctx.reply("poll.unknown", "input", input);
            return null;
        }
        return p;
    }

    private List<String> ids(CommandSender sender, boolean openOnly) {
        boolean admin = sender.hasPermission(BambooPolls.ADMIN_PERMISSION);
        List<String> out = new ArrayList<>();
        for (Poll p : plugin.store().all()) {
            if (openOnly && p.status() != Poll.Status.OPEN) continue;
            if (p.status() == Poll.Status.DRAFT && !admin) continue;
            out.add(String.valueOf(p.id()));
        }
        return out;
    }

    private void printResults(CommandSender to, Poll p) {
        boolean admin = to.hasPermission(BambooPolls.ADMIN_PERMISSION);
        UUID viewer = to instanceof Player pl ? pl.getUniqueId() : null;
        if (viewer != null && !p.resultsVisible(viewer, admin)) {
            plugin.messages().send(to, "results.hidden", "id", p.id());
            return;
        }
        plugin.messages().send(to, "results.header", "id", p.id(), "question", p.question(), "voters", p.voters(), "status", statusWord(p));
        int[] counts = p.counts();
        List<Integer> winners = p.winners();
        for (int i = 0; i < p.options().size(); i++) {
            plugin.messages().send(to, winners.contains(i) ? "results.line-top" : "results.line", "n", i + 1,
                    "option", p.options().get(i).text(), "percent", Math.round(p.share(i) * 100), "votes", counts[i]);
        }
    }

    private void printOpen(CommandSender to) {
        List<Poll> open = new ArrayList<>();
        for (Poll p : plugin.store().all()) if (p.status() == Poll.Status.OPEN) open.add(p);
        if (open.isEmpty()) {
            plugin.messages().send(to, "list.empty");
            return;
        }
        plugin.messages().send(to, "list.header", "count", open.size());
        long now = System.currentTimeMillis();
        for (Poll p : open) {
            String left = p.ends() > 0 ? TimeText.format(p.timeLeft(now)) : plugin.messages().raw("time.no-end", "no end");
            Object[] ph = {"id", p.id(), "question", p.question(), "voters", p.voters(), "left", left};
            if (to instanceof Player player) {
                Chat.send(player, plugin.messages().lines("list.line", ph), "/polls view " + p.id(), plugin.messages().get("announce.hover-vote"));
            } else {
                plugin.messages().send(to, "list.line", ph);
            }
        }
    }

    private void printVoters(CommandSender to, Poll p) {
        if (!p.showVoters()) {
            plugin.messages().send(to, "voters.anonymous", "id", p.id());
            return;
        }
        plugin.messages().send(to, "voters.header", "id", p.id(), "voters", p.voters());
        for (int i = 0; i < p.options().size(); i++) {
            List<String> names = new ArrayList<>();
            for (Map.Entry<UUID, Poll.Vote> e : p.votes().entrySet()) if (e.getValue().has(i)) names.add(e.getValue().name());
            plugin.messages().send(to, "voters.line", "n", i + 1, "option", p.options().get(i).text(),
                    "names", names.isEmpty() ? "-" : String.join(", ", names));
        }
    }

    private String statusWord(Poll p) {
        return plugin.messages().raw("results.status-" + p.status().name().toLowerCase(java.util.Locale.ROOT), p.status().name().toLowerCase(java.util.Locale.ROOT));
    }
}
