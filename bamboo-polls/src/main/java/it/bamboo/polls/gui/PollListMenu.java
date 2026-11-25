package it.bamboo.polls.gui;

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

/**
 * {@code /polls}: open polls first (the ones waiting for your vote glow), then drafts (admins) and recently ended ones.
 * <pre>
 *  ·  ·  ·  · [polls] ·  ·  ·  ·
 *  ·  p  p  p  p  p  p  p  ·
 *  ·  p  p  p  p  p  p  p  ·        28 per page
 *  ·  p  p  p  p  p  p  p  ·
 *  ·  p  p  p  p  p  p  p  ·
 *  close ·  · prev [create] next ·  ·  ·
 * </pre>
 */
public final class PollListMenu extends PollsMenu {

    public static final String MENU = "list";
    private static final int[] SLOTS = {10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25,
            28, 29, 30, 31, 32, 33, 34, 37, 38, 39, 40, 41, 42, 43};
    private static final int HEADER = 4, CLOSE = 45, PREV = 48, CREATE = 49, NEXT = 50;
    /** Options listed with their share in a poll's tooltip. */
    private static final int PREVIEW = 5;

    private int page;

    public PollListMenu(BambooPolls plugin, Player viewer) {
        super(plugin, viewer, Text.apply(plugin.gui().string(MENU + ".title", "&8Polls")), 6);
    }

    @Override
    protected void build() {
        GuiConfig g = plugin.gui();
        fillEmpty(g.filler(MENU, Material.BLACK_STAINED_GLASS_PANE));
        List<Poll> polls = plugin.service().visibleTo(viewer);
        int open = 0;
        for (Poll p : polls) if (p.status() == Poll.Status.OPEN) open++;
        setButton(g.template(MENU + ".header", ItemTemplate.of(HEADER, Material.BELL, "&d&lPolls",
                        "&7Open polls: &f{open}", "&7Waiting for your vote: &f{waiting}"))
                .toBuilder("open", open, "waiting", plugin.service().waitingFor(viewer).size()).build());

        int pages = Math.max(1, (polls.size() + SLOTS.length - 1) / SLOTS.length);
        page = Math.max(0, Math.min(page, pages - 1));
        for (int i = 0; i < SLOTS.length; i++) {
            int index = page * SLOTS.length + i;
            if (index >= polls.size()) break;
            drawPoll(polls.get(index), SLOTS[i]);
        }
        if (polls.isEmpty()) {
            put(22, item(Material.MAP, g.string(MENU + ".empty", "&7There are no polls right now."), List.of(), false));
        }

        setButton(g.close(MENU, CLOSE).toBuilder().onClick(e -> close()).build());
        if (page > 0) {
            setButton(g.template(MENU + ".previous", ItemTemplate.of(PREV, Material.ARROW, "&e← Previous page")).withSlot(PREV)
                    .toBuilder().onClick(e -> {
                        page--;
                        refresh();
                    }).build());
        }
        if (page < pages - 1) {
            setButton(g.template(MENU + ".next", ItemTemplate.of(NEXT, Material.ARROW, "&eNext page →")).withSlot(NEXT)
                    .toBuilder().onClick(e -> {
                        page++;
                        refresh();
                    }).build());
        }
        if (admin()) {
            setButton(g.template(MENU + ".create", ItemTemplate.of(CREATE, Material.WRITABLE_BOOK, "&a&l+ New poll",
                    "&7Type the question in chat,", "&7then add the options.")).withSlot(CREATE).toBuilder()
                    .onClick(e -> ask("editor.enter-question", text -> {
                        Poll p = plugin.service().create(viewer, text);
                        new PollEditMenu(plugin, viewer, p.id()).open();
                    }, this::open)).build());
        }
    }

    private void drawPoll(Poll p, int slot) {
        GuiConfig g = plugin.gui();
        boolean voted = p.hasVoted(viewer.getUniqueId());
        boolean waiting = p.status() == Poll.Status.OPEN && !voted && plugin.service().mayVote(viewer, p);
        String kind = switch (p.status()) {
            case DRAFT -> "draft";
            case OPEN -> waiting ? "waiting" : "open";
            case ENDED -> "ended";
        };
        Material m = g.material(MENU + ".material-" + kind, switch (kind) {
            case "draft" -> Material.PAPER;
            case "waiting" -> Material.WRITABLE_BOOK;
            case "open" -> Material.BOOK;
            default -> Material.ENCHANTED_BOOK;
        });
        List<String> lore = new ArrayList<>(question(p));
        lore.add("");
        lore.add(status(p));
        lore.add(Text.apply(g.string(MENU + ".votes", "&7Votes: &f{voters}"), "voters", p.voters()));
        if (voted) lore.add(g.string(MENU + ".you-voted", "&a✔ You voted"));
        else if (waiting) lore.add(g.string(MENU + ".not-voted", "&e✎ You haven't voted yet"));
        else if (p.status() == Poll.Status.OPEN && !plugin.service().mayVote(viewer, p)) lore.add(g.string(MENU + ".cant-vote", "&8You can't vote in this one"));
        if (p.resultsVisible(viewer.getUniqueId(), admin()) && p.voters() > 0) {
            lore.add("");
            List<Integer> order = new ArrayList<>();
            for (int i = 0; i < p.options().size(); i++) order.add(i);
            int[] counts = p.counts();
            order.sort((a, b) -> Integer.compare(counts[b], counts[a]));
            for (int k = 0; k < Math.min(PREVIEW, order.size()); k++) {
                int i = order.get(k);
                lore.add(Text.apply(g.string(MENU + ".result-line", "&f{percent}% &7{option}"),
                        "percent", Math.round(p.share(i) * 100), "option", p.options().get(i).text()));
            }
            if (order.size() > PREVIEW) lore.add(Text.apply(g.string(MENU + ".more", "&8+{n} more"), "n", order.size() - PREVIEW));
        }
        lore.add("");
        lore.add(g.string(MENU + ".click-" + kind, switch (kind) {
            case "draft" -> "&eClick to edit";
            case "waiting" -> "&eClick to vote";
            case "open" -> "&eClick to see the poll";
            default -> "&eClick to see the results";
        }));
        String name = Text.apply(g.string(MENU + ".name", "&d&lPoll #{id}"), "id", p.id());
        setButton(GuiButton.builder().customItem(item(new org.bukkit.inventory.ItemStack(m), name, lore, waiting)).slot(slot)
                .onClick(e -> navigate(() -> p.status() == Poll.Status.DRAFT
                        ? new PollEditMenu(plugin, viewer, p.id()) : new PollMenu(plugin, viewer, p.id()))).build());
    }
}
