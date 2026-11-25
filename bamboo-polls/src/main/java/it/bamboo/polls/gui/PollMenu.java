package it.bamboo.polls.gui;

import it.bamboo.core.gui.ConfirmGui;
import it.bamboo.core.gui.GuiButton;
import it.bamboo.core.gui.GuiConfig;
import it.bamboo.core.gui.ItemTemplate;
import it.bamboo.core.text.Text;
import it.bamboo.polls.BambooPolls;
import it.bamboo.polls.poll.Poll;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.UUID;

/**
 * One poll: an option per row, with a bar showing its share of the votes once the player may see the results.
 * <pre>
 *  [option] ▮ ▮ ▮ ▮ ▯ ▯ ▯ [45%]      the bar is the option's share of the voters (7 cells, ~14% each);
 *  [option] ▮ ▮ ▯ ▯ ▯ ▯ ▯ [20%]      the marker on the right says when it is your vote;
 *  ...                                5 options per page
 *  back · prev [edit] [poll] [submit|take back] next · ·
 * </pre>
 * Voting: click an option. Polls whose votes can't be changed first collect the choice, then ask to confirm it.
 * Every viewer sees the bars move as votes come in.
 */
public final class PollMenu extends PollsMenu {

    public static final String MENU = "poll";
    private static final int PER_PAGE = 5, BAR = 7;
    private static final int BACK = 45, PREV = 47, EDIT = 48, INFO = 49, ACTION = 50, NEXT = 51;

    private final int pollId;
    private int page;
    /** The choice being made in a poll whose vote is final, before it is confirmed. */
    private final TreeSet<Integer> pending = new TreeSet<>();

    public PollMenu(BambooPolls plugin, Player viewer, int pollId) {
        super(plugin, viewer, menuTitle(plugin, pollId), 6);
        this.pollId = pollId;
    }

    private static String menuTitle(BambooPolls plugin, int id) {
        Poll p = plugin.store().get(id);
        return Text.apply(plugin.gui().string(MENU + ".title", "&8{question}"), "question", p == null ? "#" + id : shortQuestion(p, 32));
    }

    public int pollId() {
        return pollId;
    }

    @Override
    public void onChanged(Poll poll) {
        if (poll == null || poll.id() == pollId) refresh();
    }

    @Override
    protected void build() {
        Poll p = plugin.store().get(pollId);
        if (p == null || (p.status() == Poll.Status.DRAFT && !admin())) {
            abort(plugin.messages().get("poll.unknown", "input", pollId));
            return;
        }
        GuiConfig g = plugin.gui();
        fillEmpty(g.filler(MENU, Material.BLACK_STAINED_GLASS_PANE));
        int options = p.options().size();
        int pages = Math.max(1, (options + PER_PAGE - 1) / PER_PAGE);
        page = Math.max(0, Math.min(page, pages - 1));
        for (int r = 0; r < PER_PAGE; r++) {
            int index = page * PER_PAGE + r;
            if (index >= options) break;
            drawOption(p, index, r);
        }

        setButton(g.template(MENU + ".back", ItemTemplate.of(BACK, Material.ARROW, "&c← Polls", "&7Back to every poll"))
                .withSlot(BACK).toBuilder().onClick(e -> navigate(() -> new PollListMenu(plugin, viewer))).build());
        if (page > 0) {
            setButton(g.template(MENU + ".previous", ItemTemplate.of(PREV, Material.ARROW, "&e← Options before")).withSlot(PREV)
                    .toBuilder().onClick(e -> {
                        page--;
                        refresh();
                    }).build());
        }
        if (page < pages - 1) {
            setButton(g.template(MENU + ".next", ItemTemplate.of(NEXT, Material.ARROW, "&eMore options →")).withSlot(NEXT)
                    .toBuilder().onClick(e -> {
                        page++;
                        refresh();
                    }).build());
        }
        if (admin()) {
            setButton(g.template(MENU + ".edit", ItemTemplate.of(EDIT, Material.COMPARATOR, "&6Edit this poll", "&8Admins only"))
                    .withSlot(EDIT).toBuilder().onClick(e -> navigate(() -> new PollEditMenu(plugin, viewer, pollId))).build());
        }
        drawInfo(p);
        drawAction(p);
    }

    // ------------------------------------------------------------------ the options

    private void drawOption(Poll p, int index, int row) {
        GuiConfig g = plugin.gui();
        UUID me = viewer.getUniqueId();
        Poll.Vote mine = p.vote(me);
        boolean visible = p.resultsVisible(me, admin());
        int[] counts = p.counts();
        double share = p.share(index);
        List<Integer> winners = p.winners();
        boolean leading = visible && winners.contains(index);
        boolean chosen = mine != null && mine.has(index);
        boolean picked = pending.contains(index);
        String percent = String.valueOf(Math.round(share * 100));
        Object[] ph = {"percent", percent, "votes", counts[index], "voters", p.voters(), "n", index + 1,
                "option", p.options().get(index).text(), "max", p.choices()};

        // The option itself: click to vote.
        List<String> lore = new ArrayList<>();
        if (visible) lore.add(Text.apply(g.string(MENU + ".share", "&f{percent}% &7of the voters &8· &f{votes} &7votes"), ph));
        else lore.add(g.string(p.results() == Poll.Results.AFTER_END ? MENU + ".hidden-until-end" : MENU + ".hidden-until-vote",
                p.results() == Poll.Results.AFTER_END ? "&7Results when the poll ends" : "&7Results once you have voted"));
        if (leading) lore.add(g.string(p.status() == Poll.Status.ENDED ? MENU + ".winner" : MENU + ".leading",
                p.status() == Poll.Status.ENDED ? "&6★ Winner" : "&6★ In the lead"));
        if (chosen) lore.add(g.string(MENU + ".your-vote", "&a✔ Your vote"));
        else if (picked) lore.add(g.string(MENU + ".selected", "&e● Selected: confirm below"));
        if (visible && p.showVoters()) {
            List<String> names = voters(p, index, 8);
            if (!names.isEmpty()) lore.add(Text.apply(g.string(MENU + ".voted-by", "&7Voted by: &f{names}"), "names", String.join("&7, &f", names)));
        }
        String hint = hint(p, mine, chosen || picked);
        if (hint != null) {
            lore.add("");
            lore.add(Text.apply(hint, ph));
        }
        String name = Text.apply(g.string(MENU + ".option-name", "&f&l{n}. &f{option}"), ph);
        int slot = row * 9;
        setButton(GuiButton.builder().customItem(item(optionIcon(p, index), name, lore, chosen || picked || (leading && p.status() == Poll.Status.ENDED)))
                .slot(slot).onClick(e -> click(index)).build());

        // The bar.
        int filled = visible ? (counts[index] == 0 ? 0 : Math.max(1, (int) Math.round(share * BAR))) : 0;
        Material on = colored(index, "STAINED_GLASS_PANE", Material.LIME_STAINED_GLASS_PANE);
        Material off = g.material(MENU + ".bar-empty", Material.GRAY_STAINED_GLASS_PANE);
        Material hidden = g.material(MENU + ".bar-hidden", Material.LIGHT_GRAY_STAINED_GLASS_PANE);
        String barName = visible ? Text.apply(g.string(MENU + ".bar-name", "&f{percent}% &8· &7{votes} votes"), ph)
                : g.string(MENU + ".bar-hidden-name", "&7?");
        for (int c = 0; c < BAR; c++) {
            Material m = !visible ? hidden : c < filled ? on : off;
            put(slot + 1 + c, item(m, barName, List.of(), leading && c < filled));
        }

        // The marker: your vote, your pending choice, or the share.
        Material marker = chosen ? Material.LIME_DYE : picked ? Material.YELLOW_DYE : Material.GRAY_DYE;
        String markerName = chosen ? g.string(MENU + ".marker-vote", "&a✔ Your vote")
                : picked ? g.string(MENU + ".marker-selected", "&e● Selected")
                : visible ? Text.apply(g.string(MENU + ".marker-share", "&f{percent}%"), ph) : "&7-";
        put(slot + 8, item(marker, markerName, List.of(), chosen));
    }

    /** What clicking an option does, or null when it does nothing. */
    private String hint(Poll p, Poll.Vote mine, boolean selected) {
        GuiConfig g = plugin.gui();
        if (p.status() != Poll.Status.OPEN) return null;
        if (!plugin.service().mayVote(viewer, p)) return g.string(MENU + ".hint-not-allowed", "&8You can't vote in this poll.");
        if (mine != null && !p.changeVote()) return g.string(MENU + ".hint-final", "&8Your vote is final.");
        if (p.choices() > 1) return g.string(MENU + (selected ? ".hint-untick" : ".hint-tick"),
                selected ? "&eClick to untick it" : "&eClick to tick it &7(up to {max})");
        if (!p.changeVote()) return g.string(MENU + ".hint-choose", "&eClick to choose it, then confirm");
        return selected ? null : g.string(MENU + (mine == null ? ".hint-vote" : ".hint-change"),
                mine == null ? "&eClick to vote for it" : "&eClick to change your vote to this");
    }

    private List<String> voters(Poll p, int index, int max) {
        List<String> names = new ArrayList<>();
        int more = 0;
        for (Map.Entry<UUID, Poll.Vote> e : p.votes().entrySet()) {
            if (!e.getValue().has(index)) continue;
            if (names.size() < max) names.add(e.getValue().name());
            else more++;
        }
        if (more > 0) names.add(Text.apply(plugin.gui().string(MENU + ".voted-by-more", "&8+{n}"), "n", more));
        return names;
    }

    private void click(int index) {
        Poll p = plugin.store().get(pollId);
        if (p == null || p.status() != Poll.Status.OPEN) return;
        UUID me = viewer.getUniqueId();
        Poll.Vote mine = p.vote(me);
        if (!p.changeVote()) {
            if (mine != null) {
                plugin.messages().send(viewer, "vote.final", "id", p.id());
                plugin.settings().sound("error").play(viewer);
                return;
            }
            // Collect the choice; the vote is cast when it is confirmed.
            if (p.choices() == 1) {
                pending.clear();
                pending.add(index);
            } else if (!pending.remove(index)) {
                if (pending.size() >= p.choices()) {
                    plugin.messages().send(viewer, "vote.too-many", "max", p.choices(), "id", p.id());
                    plugin.settings().sound("error").play(viewer);
                    return;
                }
                pending.add(index);
            }
            plugin.settings().sound("click").play(viewer);
            refresh();
            return;
        }
        if (p.choices() == 1) {
            if (mine != null && mine.has(index)) return;
            plugin.service().vote(viewer, p, List.of(index));
            return;
        }
        TreeSet<Integer> picks = new TreeSet<>(mine == null ? List.of() : mine.choices());
        if (!picks.remove(index)) {
            if (picks.size() >= p.choices()) {
                plugin.messages().send(viewer, "vote.too-many", "max", p.choices(), "id", p.id());
                plugin.settings().sound("error").play(viewer);
                return;
            }
            picks.add(index);
        }
        if (picks.isEmpty()) plugin.service().withdraw(viewer, p);
        else plugin.service().vote(viewer, p, picks);
    }

    // ------------------------------------------------------------------ the bottom row

    private void drawInfo(Poll p) {
        GuiConfig g = plugin.gui();
        List<String> lore = new ArrayList<>(question(p));
        lore.add("");
        lore.add(status(p));
        lore.add(Text.apply(g.string(MENU + ".info-voters", "&7Votes: &f{voters}"), "voters", p.voters()));
        lore.add(p.choices() > 1 ? Text.apply(g.string(MENU + ".rule-choices", "&7You can pick up to &f{max} &7options"), "max", p.choices())
                : g.string(MENU + ".rule-one", "&7You can pick one option"));
        lore.add(p.changeVote() ? g.string(MENU + ".rule-change", "&7You can change your vote while it's open")
                : g.string(MENU + ".rule-final", "&7Votes can't be changed"));
        lore.add(g.string(MENU + ".rule-results-" + p.results().name().toLowerCase(java.util.Locale.ROOT), switch (p.results()) {
            case ALWAYS -> "&7Everyone sees the results";
            case AFTER_VOTE -> "&7You see the results once you vote";
            case AFTER_END -> "&7The results show when it ends";
        }));
        if (p.showVoters()) lore.add(g.string(MENU + ".rule-voters", "&7Everyone sees who voted what"));
        if (p.rewards()) lore.add(g.string(MENU + ".rule-reward", "&6Voting gives a reward"));
        if (admin() && !p.resultsVisible(viewer.getUniqueId(), false) && p.status() == Poll.Status.OPEN) {
            lore.add(g.string(MENU + ".admin-view", "&8(you see the results because you are an admin)"));
        }
        String name = Text.apply(g.string(MENU + ".info-name", "&d&lPoll #{id}"), "id", p.id());
        put(INFO, item(g.material(MENU + ".info-material", Material.BELL), name, lore, false));
    }

    private void drawAction(Poll p) {
        GuiConfig g = plugin.gui();
        if (p.status() != Poll.Status.OPEN) return;
        Poll.Vote mine = p.vote(viewer.getUniqueId());
        if (!p.changeVote() && mine == null && !pending.isEmpty()) {
            List<String> names = new ArrayList<>();
            for (int i : pending) names.add(p.options().get(i).text());
            String choice = String.join("&7, &f", names);
            setButton(g.template(MENU + ".submit", ItemTemplate.of(ACTION, Material.LIME_CONCRETE, "&a&lConfirm my vote",
                            "&7You chose: &f{choice}", "&8It can't be changed afterwards.")).withSlot(ACTION)
                    .toBuilder("choice", choice).glow(true).onClick(e -> confirm(choice)).build());
        } else if (p.changeVote() && mine != null) {
            setButton(g.template(MENU + ".withdraw", ItemTemplate.of(ACTION, Material.RED_DYE, "&cTake my vote back",
                    "&7Your vote no longer counts,", "&7until you vote again.")).withSlot(ACTION).toBuilder()
                    .onClick(e -> plugin.service().withdraw(viewer, p)).build());
        }
    }

    private void confirm(String choice) {
        List<Integer> picks = new ArrayList<>(pending);
        List<String> lore = Text.applyLines(plugin.gui().lines(MENU + ".confirm-lore", List.of("&7Your vote: &f{choice}",
                "&8It can't be changed afterwards.")), "choice", choice);
        new ConfirmGui(plugin, viewer, Text.apply(plugin.gui().string(MENU + ".confirm-title", "&8Confirm your vote")), lore,
                () -> {
                    Poll p = plugin.store().get(pollId);
                    if (p != null && plugin.service().vote(viewer, p, picks)) pending.clear();
                    open();
                }, this::open).open();
    }
}
