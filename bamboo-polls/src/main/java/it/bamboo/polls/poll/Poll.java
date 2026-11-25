package it.bamboo.polls.poll;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

/**
 * A poll: a question, its options, its rules and every vote. Pure: no Bukkit, so the voting rules are unit tested.
 * <p>
 * A poll is a {@link Status#DRAFT} while an admin prepares it (only admins see it), {@link Status#OPEN} once started
 * and {@link Status#ENDED} when its time is up or an admin ends it. Every player has at most one vote, which picks
 * one to {@link #choices()} options. Main thread only.
 */
public final class Poll {

    public enum Status {DRAFT, OPEN, ENDED}

    /** When players see how the others voted. Admins always can. */
    public enum Results {
        ALWAYS, AFTER_VOTE, AFTER_END;

        public static Results parse(String text, Results def) {
            if (text == null) return def;
            try {
                return valueOf(text.trim().toUpperCase(Locale.ROOT).replace('-', '_'));
            } catch (IllegalArgumentException e) {
                return def;
            }
        }
    }

    /** Why a vote was not taken. */
    public enum Refusal {NOT_OPEN, NO_CHOICE, TOO_MANY, UNKNOWN_OPTION, FINAL}

    /** @param icon a material name or {@code head-<base64>}; empty = the option's colour */
    public record Option(String text, String icon) {
    }

    /** A player's vote: the options picked (sorted), their name when they voted, and when. */
    public record Vote(String name, List<Integer> choices, long time) {
        public Vote {
            choices = List.copyOf(choices);
        }

        public boolean has(int option) {
            return choices.contains(option);
        }
    }

    public static final int MAX_QUESTION = 200;
    public static final int MAX_OPTION = 80;

    private final int id;
    private String question;
    private final List<Option> options = new ArrayList<>();
    private int choices = 1;
    private boolean changeVote = true;
    private Results results = Results.AFTER_VOTE;
    private boolean showVoters;
    private String permission = "";
    private boolean rewards;
    /** How long the poll runs once started, in ms; 0 = until an admin ends it. */
    private long duration;
    private Status status = Status.DRAFT;
    private String author = "";
    private long created, started, ends, ended;
    private final Map<UUID, Vote> votes = new LinkedHashMap<>();
    private final Set<UUID> rewarded = new HashSet<>();

    public Poll(int id, String question, long created) {
        this.id = id;
        this.question = clip(question, MAX_QUESTION);
        this.created = created;
    }

    // ------------------------------------------------------------------ voting

    /**
     * {@code player} votes for {@code picks} (option indexes), replacing their previous vote if changes are allowed.
     *
     * @return null when the vote is taken, otherwise why not
     */
    public Refusal vote(UUID player, String name, Collection<Integer> picks, long now) {
        if (status != Status.OPEN) return Refusal.NOT_OPEN;
        Set<Integer> set = new TreeSet<>(picks);
        if (set.isEmpty()) return Refusal.NO_CHOICE;
        if (set.size() > choices) return Refusal.TOO_MANY;
        for (int i : set) if (i < 0 || i >= options.size()) return Refusal.UNKNOWN_OPTION;
        if (votes.containsKey(player) && !changeVote) return Refusal.FINAL;
        votes.put(player, new Vote(name == null ? "" : name, new ArrayList<>(set), now));
        return null;
    }

    /** Takes a vote back (multiple-choice polls: the last option unticked). Only while open and changes are allowed. */
    public boolean withdraw(UUID player) {
        if (status != Status.OPEN || !changeVote) return false;
        return votes.remove(player) != null;
    }

    public Vote vote(UUID player) {
        return votes.get(player);
    }

    public boolean hasVoted(UUID player) {
        return votes.containsKey(player);
    }

    /** Every vote, in the order they were first cast. */
    public Map<UUID, Vote> votes() {
        return Collections.unmodifiableMap(votes);
    }

    /** True the first time only: a reward is given once per poll, not again when a player changes their vote. */
    public boolean markRewarded(UUID player) {
        return rewarded.add(player);
    }

    public Set<UUID> rewarded() {
        return Collections.unmodifiableSet(rewarded);
    }

    // ------------------------------------------------------------------ results

    /** Votes per option. */
    public int[] counts() {
        int[] out = new int[options.size()];
        for (Vote v : votes.values()) {
            for (int i : v.choices()) if (i >= 0 && i < out.length) out[i]++;
        }
        return out;
    }

    /** Players who voted. */
    public int voters() {
        return votes.size();
    }

    /** Share of the voters who picked {@code option} (0-1). With several choices, the shares add up to more than 1. */
    public double share(int option) {
        int[] c = counts();
        return votes.isEmpty() || option < 0 || option >= c.length ? 0 : c[option] / (double) votes.size();
    }

    /** The options with the most votes (several on a tie); empty while nobody voted. */
    public List<Integer> winners() {
        int[] c = counts();
        int max = 0;
        for (int n : c) max = Math.max(max, n);
        List<Integer> out = new ArrayList<>();
        if (max == 0) return out;
        for (int i = 0; i < c.length; i++) if (c[i] == max) out.add(i);
        return out;
    }

    /** Whether {@code viewer} may see how everyone voted. */
    public boolean resultsVisible(UUID viewer, boolean admin) {
        if (admin || status == Status.ENDED) return true;
        return switch (results) {
            case ALWAYS -> true;
            case AFTER_VOTE -> votes.containsKey(viewer);
            case AFTER_END -> false;
        };
    }

    // ------------------------------------------------------------------ lifecycle

    /** Opens the poll; it ends {@link #duration()} later (never by itself when the duration is 0). */
    public void start(long now) {
        if (status != Status.DRAFT) throw new IllegalStateException("Poll " + id + " is not a draft");
        status = Status.OPEN;
        started = now;
        ends = duration > 0 ? now + duration : 0;
    }

    public void end(long now) {
        if (status != Status.OPEN) throw new IllegalStateException("Poll " + id + " is not open");
        status = Status.ENDED;
        ended = now;
    }

    /** True when the poll is open and its time is up. */
    public boolean due(long now) {
        return status == Status.OPEN && ends > 0 && now >= ends;
    }

    /** Milliseconds until the poll ends; -1 when it has no end time or isn't open. */
    public long timeLeft(long now) {
        return status == Status.OPEN && ends > 0 ? Math.max(0, ends - now) : -1;
    }

    /** Options can be added and removed, and the rules changed, only before the poll starts. */
    public boolean editable() {
        return status == Status.DRAFT;
    }

    // ------------------------------------------------------------------ editing

    public void question(String text) {
        this.question = clip(text, MAX_QUESTION);
    }

    /** @return false when the poll already has {@code max} options or can't change */
    public boolean addOption(String text, String icon, int max) {
        if (!editable() || options.size() >= max) return false;
        options.add(new Option(clip(text, MAX_OPTION), icon == null ? "" : icon));
        return true;
    }

    public boolean removeOption(int index) {
        if (!editable() || index < 0 || index >= options.size()) return false;
        options.remove(index);
        choices = Math.max(1, Math.min(choices, Math.max(1, options.size())));
        return true;
    }

    /** Renaming is allowed while the poll is open too (to fix a typo); the votes stay with the option. */
    public boolean renameOption(int index, String text) {
        if (index < 0 || index >= options.size() || status == Status.ENDED) return false;
        options.set(index, new Option(clip(text, MAX_OPTION), options.get(index).icon()));
        return true;
    }

    public boolean iconOption(int index, String icon) {
        if (index < 0 || index >= options.size()) return false;
        options.set(index, new Option(options.get(index).text(), icon == null ? "" : icon));
        return true;
    }

    public void choices(int n) {
        if (editable()) choices = Math.max(1, Math.min(Math.max(1, options.size()), n));
    }

    public void changeVote(boolean allowed) {
        if (editable()) changeVote = allowed;
    }

    public void results(Results r) {
        if (r != null) results = r;
    }

    public void showVoters(boolean show) {
        if (editable()) showVoters = show;
    }

    public void permission(String p) {
        permission = p == null ? "" : p.trim();
    }

    public void rewards(boolean on) {
        rewards = on;
    }

    /** Before the start: how long it will run. While open: moves the end to {@code duration} after the start. */
    public void duration(long ms) {
        duration = Math.max(0, ms);
        if (status == Status.OPEN) ends = duration > 0 ? started + duration : 0;
    }

    public void author(String name) {
        author = name == null ? "" : name;
    }

    private static String clip(String text, int max) {
        String t = text == null ? "" : text.trim();
        return t.length() > max ? t.substring(0, max) : t;
    }

    // ------------------------------------------------------------------ accessors

    public int id() {
        return id;
    }

    public String question() {
        return question;
    }

    public List<Option> options() {
        return Collections.unmodifiableList(options);
    }

    public int choices() {
        return choices;
    }

    public boolean changeVote() {
        return changeVote;
    }

    public Results results() {
        return results;
    }

    public boolean showVoters() {
        return showVoters;
    }

    /** Extra permission needed to vote; empty = none. */
    public String permission() {
        return permission;
    }

    public boolean rewards() {
        return rewards;
    }

    public long duration() {
        return duration;
    }

    public Status status() {
        return status;
    }

    public String author() {
        return author;
    }

    public long created() {
        return created;
    }

    public long started() {
        return started;
    }

    /** When it ends (0 = when an admin ends it). */
    public long ends() {
        return ends;
    }

    public long ended() {
        return ended;
    }

    // ------------------------------------------------------------------ loading (PollCodec)

    void load(Status status, long started, long ends, long ended, int choices, boolean changeVote, boolean showVoters) {
        this.status = status;
        this.started = started;
        this.ends = ends;
        this.ended = ended;
        this.changeVote = changeVote;
        this.showVoters = showVoters;
        this.choices = Math.max(1, Math.min(Math.max(1, options.size()), choices));
    }

    void loadOption(String text, String icon) {
        options.add(new Option(clip(text, MAX_OPTION), icon == null ? "" : icon));
    }

    void loadVote(UUID player, Vote vote) {
        List<Integer> valid = new ArrayList<>();
        for (int i : vote.choices()) if (i >= 0 && i < options.size() && !valid.contains(i)) valid.add(i);
        if (!valid.isEmpty()) votes.put(player, new Vote(vote.name(), valid, vote.time()));
    }

    void loadRewarded(UUID player) {
        rewarded.add(player);
    }
}
