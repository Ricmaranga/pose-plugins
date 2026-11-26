package it.bamboo.polls.poll;

import it.bamboo.core.BambooCore;
import it.bamboo.core.economy.Currency;
import it.bamboo.polls.BambooPolls;
import it.bamboo.polls.Chat;
import it.bamboo.polls.PollsSettings;
import it.bamboo.polls.TimeText;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.logging.Level;

/**
 * Runs the polls: starts and ends them (on time, every second), takes votes and gives the vote rewards, announces
 * new and finished polls with a clickable chat line, and reminds players who haven't voted. Main thread only.
 */
public final class PollService {

    private static final long REFRESH_MS = 20_000;

    private final BambooPolls plugin;
    /** Polls whose "ending soon" reminder was sent (since the last restart). */
    private final Set<Integer> warned = new HashSet<>();
    private BukkitTask task;
    private long lastReminder, lastRefresh;

    public PollService(BambooPolls plugin) {
        this.plugin = plugin;
    }

    private PollStore store() {
        return plugin.store();
    }

    public void start() {
        lastReminder = lastRefresh = System.currentTimeMillis();
        task = plugin.tasks().timer(this::tick, 20L, 20L);
    }

    public void stop() {
        if (task != null) task.cancel();
        task = null;
    }

    // ------------------------------------------------------------------ what players see

    /** Polls {@code viewer} sees in the list: open ones, recently ended ones and, for admins, drafts and every ended one. */
    public List<Poll> visibleTo(Player viewer) {
        boolean admin = viewer.hasPermission(BambooPolls.ADMIN_PERMISSION);
        long now = System.currentTimeMillis(), keep = plugin.settings().showEndedDays() * 86_400_000L;
        List<Poll> open = new ArrayList<>(), drafts = new ArrayList<>(), ended = new ArrayList<>();
        for (Poll p : store().all()) {
            switch (p.status()) {
                case OPEN -> open.add(p);
                case DRAFT -> {
                    if (admin) drafts.add(p);
                }
                case ENDED -> {
                    if (admin || now - p.ended() < keep) ended.add(p);
                }
            }
        }
        // Newest first in each group: open, then drafts, then ended.
        List<Poll> out = new ArrayList<>();
        for (List<Poll> group : List.of(open, drafts, ended)) {
            group.sort((a, b) -> Integer.compare(b.id(), a.id()));
            out.addAll(group);
        }
        return out;
    }

    /** May {@code player} vote in {@code p} (permissions only; the poll may still be closed)? */
    public boolean mayVote(Player player, Poll p) {
        return player.hasPermission(BambooPolls.VOTE_PERMISSION) && (p.permission().isEmpty() || player.hasPermission(p.permission()));
    }

    /** Open polls {@code player} may vote in and hasn't yet. */
    public List<Poll> waitingFor(Player player) {
        List<Poll> out = new ArrayList<>();
        for (Poll p : store().all()) {
            if (p.status() == Poll.Status.OPEN && mayVote(player, p) && !p.hasVoted(player.getUniqueId())) out.add(p);
        }
        return out;
    }

    // ------------------------------------------------------------------ admin actions

    public Poll create(CommandSender by, String question) {
        Poll p = store().create(question, by.getName(), System.currentTimeMillis());
        p.duration(plugin.settings().defaultDuration());
        p.rewards(plugin.settings().rewardsByDefault());
        store().markDirty(p);
        return p;
    }

    /** Starts a draft. Tells {@code by} why not when it can't. */
    public boolean start(CommandSender by, Poll p) {
        if (p.status() != Poll.Status.DRAFT) {
            plugin.messages().send(by, "poll.not-draft", "id", p.id());
            return false;
        }
        if (p.options().size() < 2) {
            plugin.messages().send(by, "poll.need-options", "id", p.id());
            return false;
        }
        p.start(System.currentTimeMillis());
        changed(p);
        plugin.messages().send(by, "poll.started", "id", p.id());
        if (plugin.settings().announceStart()) announceStart(p);
        return true;
    }

    /** Ends an open poll now and announces the result. */
    public boolean end(CommandSender by, Poll p) {
        if (p.status() != Poll.Status.OPEN) {
            if (by != null) plugin.messages().send(by, "poll.not-open", "id", p.id());
            return false;
        }
        p.end(System.currentTimeMillis());
        warned.remove(p.id());
        changed(p);
        if (by != null) plugin.messages().send(by, "poll.ended-by-you", "id", p.id());
        if (plugin.settings().announceEnd()) announceEnd(p);
        return true;
    }

    public void delete(Poll p) {
        store().delete(p);
        warned.remove(p.id());
        plugin.refreshMenus(p);
    }

    /** Something about {@code p} changed: save it and redraw the menus showing it. */
    public void changed(Poll p) {
        store().markDirty(p);
        plugin.refreshMenus(p);
    }

    // ------------------------------------------------------------------ voting

    /** {@code player} votes for {@code picks}. Tells them how it went. */
    public boolean vote(Player player, Poll p, Collection<Integer> picks) {
        if (!mayVote(player, p)) {
            fail(player, p.permission().isEmpty() ? "command.no-permission" : "vote.not-allowed");
            return false;
        }
        boolean changing = p.hasVoted(player.getUniqueId());
        Poll.Refusal r = p.vote(player.getUniqueId(), player.getName(), picks, System.currentTimeMillis());
        if (r != null) {
            fail(player, switch (r) {
                case NOT_OPEN -> p.status() == Poll.Status.ENDED ? "vote.ended" : "vote.not-open";
                case NO_CHOICE -> "vote.no-choice";
                case TOO_MANY -> "vote.too-many";
                case UNKNOWN_OPTION -> "vote.unknown-option";
                case FINAL -> "vote.final";
            }, "max", p.choices(), "id", p.id());
            return false;
        }
        plugin.messages().send(player, changing ? "vote.changed" : "vote.counted", "id", p.id(), "choice", choiceText(p, player));
        plugin.settings().sound("vote").play(player);
        if (p.rewards() && p.markRewarded(player.getUniqueId())) reward(player, p);
        changed(p);
        return true;
    }

    /** Takes a player's vote back (multiple choice: the last option unticked). */
    public boolean withdraw(Player player, Poll p) {
        if (!p.withdraw(player.getUniqueId())) {
            fail(player, p.changeVote() ? "vote.not-open" : "vote.final", "id", p.id());
            return false;
        }
        plugin.messages().send(player, "vote.withdrawn", "id", p.id());
        plugin.settings().sound("click").play(player);
        changed(p);
        return true;
    }

    private String choiceText(Poll p, Player player) {
        Poll.Vote v = p.vote(player.getUniqueId());
        if (v == null) return "-";
        List<String> names = new ArrayList<>();
        for (int i : v.choices()) names.add(p.options().get(i).text());
        return String.join("&7, &f", names);
    }

    private void reward(Player player, Poll p) {
        double amount = plugin.settings().rewardAmount();
        if (amount > 0) {
            Currency c = BambooCore.get().currencies().get(plugin.settings().rewardCurrency());
            try {
                if (c != null && c.isAvailable() && c.deposit(player, amount)) {
                    plugin.messages().send(player, "reward.money", "amount", c.format(amount), "id", p.id());
                } else {
                    plugin.getLogger().warning("Could not give " + player.getName() + " the vote reward in '" + plugin.settings().rewardCurrency()
                            + "' (currency missing or unavailable).");
                }
            } catch (RuntimeException e) {
                plugin.getLogger().log(Level.SEVERE, "The reward currency threw while paying " + player.getName(), e);
            }
        }
        for (String cmd : plugin.settings().rewardCommands()) {
            String line = cmd.replace("{player}", player.getName()).replace("{uuid}", player.getUniqueId().toString())
                    .replace("{poll}", String.valueOf(p.id()));
            if (line.startsWith("/")) line = line.substring(1);
            try {
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), line);
            } catch (RuntimeException e) {
                plugin.getLogger().log(Level.SEVERE, "Vote reward command failed: " + line, e);
            }
        }
        plugin.messages().send(player, "reward.thanks", "id", p.id());
    }

    private void fail(Player player, String key, Object... placeholders) {
        plugin.messages().send(player, key, placeholders);
        plugin.settings().sound("error").play(player);
    }

    // ------------------------------------------------------------------ announcements

    private void announceStart(Poll p) {
        String ends = p.ends() > 0 ? TimeText.format(p.ends() - System.currentTimeMillis()) : plugin.messages().raw("time.no-end", "no end");
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (!player.hasPermission(BambooPolls.USE_PERMISSION)) continue;
            Chat.send(player, plugin.messages().lines("announce.start", "id", p.id(), "question", p.question(), "ends", ends),
                    "/polls view " + p.id(), plugin.messages().get("announce.hover-vote"));
            plugin.settings().sound("start").play(player);
        }
    }

    private void announceEnd(Poll p) {
        List<Integer> w = p.winners();
        String key;
        Object[] ph;
        int[] counts = p.counts();
        if (w.isEmpty()) {
            key = "announce.end-no-votes";
            ph = new Object[]{"id", p.id(), "question", p.question()};
        } else {
            List<String> names = new ArrayList<>();
            for (int i : w) names.add(p.options().get(i).text());
            key = w.size() == 1 ? "announce.end" : "announce.end-tie";
            ph = new Object[]{"id", p.id(), "question", p.question(), "winner", String.join("&7, &a", names),
                    "percent", Math.round(p.share(w.get(0)) * 100), "votes", counts[w.get(0)], "voters", p.voters()};
        }
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (!player.hasPermission(BambooPolls.USE_PERMISSION)) continue;
            Chat.send(player, plugin.messages().lines(key, ph), "/polls view " + p.id(), plugin.messages().get("announce.hover-results"));
            plugin.settings().sound("end").play(player);
        }
    }

    /** "You have 2 polls to vote in", clickable. Nothing when there are none. */
    public void remind(Player player) {
        List<Poll> waiting = waitingFor(player);
        if (waiting.isEmpty()) return;
        String key = waiting.size() == 1 ? "remind.one" : "remind.many";
        Poll first = waiting.get(0);
        Chat.send(player, plugin.messages().lines(key, "count", waiting.size(), "id", first.id(), "question", first.question()),
                waiting.size() == 1 ? "/polls view " + first.id() : "/polls", plugin.messages().get("announce.hover-vote"));
    }

    /**
     * The announcement when a player joins with polls to vote in: a framed list in chat, each poll clickable (soonest
     * to end first), a title on screen and a sound. Nothing when there are none.
     */
    public void welcome(Player player) {
        List<Poll> waiting = new ArrayList<>(waitingFor(player));
        if (waiting.isEmpty()) return;
        waiting.sort(Comparator.comparingLong(p -> p.ends() > 0 ? p.ends() : Long.MAX_VALUE));
        PollsSettings s = plugin.settings();
        var msg = plugin.messages();
        long now = System.currentTimeMillis();
        int count = waiting.size(), shown = Math.min(count, s.joinList());
        String hover = msg.get("announce.hover-vote");
        Chat.send(player, msg.lines("join.top"), null, null);
        Chat.send(player, msg.lines(count == 1 ? "join.one" : "join.many", "count", count),
                count == 1 ? "/polls view " + waiting.get(0).id() : "/polls", hover);
        for (Poll p : waiting.subList(0, shown)) {
            Chat.send(player, msg.lines(p.ends() > 0 ? "join.poll" : "join.poll-no-end", "question", p.question(), "id", p.id(),
                    "left", TimeText.format(p.timeLeft(now))), "/polls view " + p.id(), hover);
        }
        if (count > shown) Chat.send(player, msg.lines("join.more", "more", count - shown), "/polls", hover);
        Chat.send(player, msg.lines("join.hint"), null, null);
        Chat.send(player, msg.lines("join.bottom"), null, null);
        if (s.joinTitle()) {
            player.sendTitle(msg.get("join.title"), msg.get(count == 1 ? "join.subtitle-one" : "join.subtitle-many", "count", count), 10, 60, 20);
        }
        s.sound("join").play(player);
    }

    // ------------------------------------------------------------------ the clock

    private void tick() {
        long now = System.currentTimeMillis();
        long soon = plugin.settings().endingSoonMinutes() * 60_000L;
        for (Poll p : store().all()) {
            if (p.status() != Poll.Status.OPEN) continue;
            if (p.due(now)) {
                end(null, p);
                continue;
            }
            long left = p.timeLeft(now);
            if (soon > 0 && left >= 0 && left <= soon && p.ends() - p.started() > soon && warned.add(p.id())) endingSoon(p, left);
        }
        long every = plugin.settings().remindEveryMinutes() * 60_000L;
        if (every > 0 && now - lastReminder >= every) {
            lastReminder = now;
            for (Player player : Bukkit.getOnlinePlayers()) remind(player);
        }
        if (now - lastRefresh >= REFRESH_MS) {
            lastRefresh = now;
            plugin.refreshMenus(null); // the time left
        }
        store().flush();
    }

    private void endingSoon(Poll p, long left) {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (!mayVote(player, p) || p.hasVoted(player.getUniqueId())) continue;
            Chat.send(player, plugin.messages().lines("announce.ending-soon", "id", p.id(), "question", p.question(),
                    "left", TimeText.format(left)), "/polls view " + p.id(), plugin.messages().get("announce.hover-vote"));
        }
    }
}
