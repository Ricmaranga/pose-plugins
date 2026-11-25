package it.bamboo.polls.gui;

import it.bamboo.core.gui.ConfirmGui;
import it.bamboo.core.gui.GuiButton;
import it.bamboo.core.gui.GuiConfig;
import it.bamboo.core.gui.ItemTemplate;
import it.bamboo.core.input.ChatInput;
import it.bamboo.core.text.Text;
import it.bamboo.polls.BambooPolls;
import it.bamboo.polls.TimeText;
import it.bamboo.polls.poll.Poll;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;

/**
 * Admins prepare a poll here: the question, the options (each with its own icon) and the rules, then start it. Once a
 * poll is open its options can still be renamed and given icons, and its question, end, results, permission and
 * rewards changed; adding or removing options and the voting rules are locked, because votes depend on them.
 * <pre>
 *  ·  ·  ·  · [question] ·  ·  ·  ·
 *  ·  o  o  o  o  o  o  o  ·          options (+ add)
 *  ·  o  o  o  o  o  o  o  ·
 *  ·  o  o  o  o  o  o  o  ·
 *  · picks change results voters length permission rewards ·
 *  back · preview · [START|END] ·  ·  · delete
 * </pre>
 */
public final class PollEditMenu extends PollsMenu {

    public static final String MENU = "editor";
    private static final int[] SLOTS = {10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25, 28, 29, 30, 31, 32, 33, 34};
    private static final int QUESTION = 4, CHOICES = 37, CHANGE = 38, RESULTS = 39, VOTERS = 40, LENGTH = 41,
            PERMISSION = 42, REWARDS = 43, BACK = 45, PREVIEW = 47, LIFECYCLE = 49, DELETE = 53;

    private final int pollId;

    public PollEditMenu(BambooPolls plugin, Player viewer, int pollId) {
        super(plugin, viewer, Text.apply(plugin.gui().string(MENU + ".title", "&8Edit poll #{id}"), "id", pollId), 6);
        this.pollId = pollId;
    }

    @Override
    public void onChanged(Poll poll) {
        if (poll == null || poll.id() == pollId) refresh();
    }

    @Override
    protected void build() {
        Poll p = plugin.store().get(pollId);
        if (p == null || !admin()) {
            abort(plugin.messages().get("poll.unknown", "input", pollId));
            return;
        }
        GuiConfig g = plugin.gui();
        fillEmpty(g.filler(MENU, Material.BLACK_STAINED_GLASS_PANE));
        boolean draft = p.editable(), ended = p.status() == Poll.Status.ENDED;

        List<String> q = new ArrayList<>(question(p));
        q.add("");
        q.add(status(p));
        if (!ended) q.add(g.string(MENU + ".click-change", "&eClick to change"));
        setButton(GuiButton.builder().customItem(item(Material.WRITABLE_BOOK, Text.apply(g.string(MENU + ".question", "&d&lPoll #{id}"),
                "id", p.id()), q, false)).slot(QUESTION).onClick(e -> {
            if (!ended) edit("editor.enter-question", text -> {
                p.question(text);
                return true;
            });
        }).build());

        int[] counts = p.counts();
        for (int i = 0; i < p.options().size() && i < SLOTS.length; i++) {
            int index = i;
            List<String> lore = new ArrayList<>();
            if (!draft) lore.add(Text.apply(g.string(MENU + ".option-votes", "&7Votes: &f{votes}"), "votes", counts[i]));
            if (!ended) lore.add(g.string(MENU + ".option-rename", "&eLeft-click: rename"));
            lore.add(g.string(MENU + ".option-icon", "&eRight-click: use the item in your hand as its icon"));
            if (draft) lore.add(g.string(MENU + ".option-remove", "&cShift-right-click: remove"));
            String name = Text.apply(g.string(MENU + ".option-name", "&f&l{n}. &f{option}"), "n", i + 1, "option", p.options().get(i).text());
            setButton(GuiButton.builder().customItem(item(optionIcon(p, i), name, lore, false)).slot(SLOTS[i])
                    .onLeft(e -> {
                        if (!ended) edit("editor.enter-option", text -> p.renameOption(index, text));
                    })
                    .onRight(e -> icon(p, index))
                    .onShiftRight(e -> {
                        if (p.removeOption(index)) plugin.service().changed(p);
                    }).build());
        }
        int next = p.options().size();
        if (draft && next < SLOTS.length && next < plugin.settings().maxOptions()) {
            setButton(g.template(MENU + ".add", ItemTemplate.of(SLOTS[next], Material.LIME_DYE, "&a&l+ Add an option",
                    "&7Type it in chat.")).withSlot(SLOTS[next]).toBuilder()
                    .onClick(e -> edit("editor.enter-option", text -> p.addOption(text, "", plugin.settings().maxOptions()))).build());
        }

        drawRules(p, draft);
        setButton(g.template(MENU + ".back", ItemTemplate.of(BACK, Material.ARROW, "&c← Polls")).withSlot(BACK).toBuilder()
                .onClick(e -> navigate(() -> new PollListMenu(plugin, viewer))).build());
        setButton(g.template(MENU + ".preview", ItemTemplate.of(PREVIEW, Material.SPYGLASS, "&ePreview",
                "&7See the poll as players do.")).withSlot(PREVIEW).toBuilder()
                .onClick(e -> navigate(() -> new PollMenu(plugin, viewer, pollId))).build());
        drawLifecycle(p);
        setButton(g.template(MENU + ".delete", ItemTemplate.of(DELETE, Material.LAVA_BUCKET, "&4Delete this poll",
                "&7With all its votes. Can't be undone.")).withSlot(DELETE).toBuilder().onClick(e -> delete(p)).build());
    }

    private void drawRules(Poll p, boolean draft) {
        GuiConfig g = plugin.gui();
        String locked = g.string(MENU + ".locked", "&8Locked once the poll has started");
        String yes = g.string(MENU + ".yes", "&ayes"), no = g.string(MENU + ".no", "&cno");

        setButton(rule(CHOICES, Material.HOPPER, Text.apply(g.string(MENU + ".choices", "&ePlayers pick: &f{n}"), "n", p.choices()),
                draft ? List.of("&7How many options a player", "&7can vote for.", "", "&eLeft-click: more · Right-click: fewer") : List.of(locked))
                .onLeft(e -> {
                    if (!draft) return;
                    p.choices(p.choices() + 1);
                    plugin.service().changed(p);
                })
                .onRight(e -> {
                    if (!draft) return;
                    p.choices(p.choices() - 1);
                    plugin.service().changed(p);
                }).build());
        setButton(rule(CHANGE, Material.REPEATER, Text.apply(g.string(MENU + ".change", "&eVotes can be changed: {value}"),
                "value", p.changeVote() ? yes : no), draft ? List.of("&7No: a vote is confirmed once", "&7and stays.", "", "&eClick to switch") : List.of(locked))
                .onClick(e -> {
                    if (!draft) return;
                    p.changeVote(!p.changeVote());
                    plugin.service().changed(p);
                }).build());
        String results = g.string(MENU + ".results-" + p.results().name().toLowerCase(Locale.ROOT), switch (p.results()) {
            case ALWAYS -> "&falways";
            case AFTER_VOTE -> "&fafter voting";
            case AFTER_END -> "&fwhen it ends";
        });
        setButton(rule(RESULTS, Material.SPYGLASS, Text.apply(g.string(MENU + ".results", "&eResults shown: {value}"), "value", results),
                List.of("&7Admins always see them.", "", "&eClick to switch"))
                .onClick(e -> {
                    Poll.Results[] all = Poll.Results.values();
                    p.results(all[(p.results().ordinal() + 1) % all.length]);
                    plugin.service().changed(p);
                }).build());
        setButton(rule(VOTERS, Material.PLAYER_HEAD, Text.apply(g.string(MENU + ".voters", "&eShow who voted what: {value}"),
                "value", p.showVoters() ? yes : no), draft ? List.of("&7No: the poll is anonymous", "&7in game.", "", "&eClick to switch") : List.of(locked))
                .onClick(e -> {
                    if (!draft) return;
                    p.showVoters(!p.showVoters());
                    plugin.service().changed(p);
                }).build());
        String length = p.duration() > 0 ? TimeText.format(p.duration()) : g.string(MENU + ".no-end", "&funtil you end it");
        setButton(rule(LENGTH, Material.CLOCK, Text.apply(g.string(MENU + ".length", "&eRuns for: &f{value}"), "value", length),
                List.of("&7From its start. While it is open,", "&7this moves its end.", "", "&eClick to type a length (2d, 12h, none)"))
                .onClick(e -> edit("editor.enter-duration", text -> {
                    long ms = TimeText.parse(text);
                    if (ms < 0) {
                        plugin.messages().send(viewer, "editor.invalid-duration", "input", text);
                        return false;
                    }
                    p.duration(ms);
                    return true;
                })).build());
        String who = p.permission().isEmpty() ? g.string(MENU + ".everyone", "&feveryone") : "&f" + p.permission();
        setButton(rule(PERMISSION, Material.NAME_TAG, Text.apply(g.string(MENU + ".permission", "&eWho can vote: {value}"), "value", who),
                List.of("&7A permission needed to vote", "&7(on top of bbpolls.vote).", "", "&eClick to type one, or 'none'"))
                .onClick(e -> edit("editor.enter-permission", text -> {
                    p.permission(ChatInput.isClear(text) ? "" : text);
                    return true;
                })).build());
        setButton(rule(REWARDS, Material.EMERALD, Text.apply(g.string(MENU + ".rewards", "&eVote rewards: {value}"), "value", p.rewards() ? yes : no),
                List.of("&7The rewards of config.yml, once", "&7per player.", "", "&eClick to switch"))
                .onClick(e -> {
                    p.rewards(!p.rewards());
                    plugin.service().changed(p);
                }).build());
    }

    private GuiButton.Builder rule(int slot, Material m, String name, List<String> lore) {
        return GuiButton.builder().customItem(item(m, name, lore, false)).slot(slot);
    }

    private void drawLifecycle(Poll p) {
        GuiConfig g = plugin.gui();
        switch (p.status()) {
            case DRAFT -> setButton(g.template(MENU + ".start", ItemTemplate.of(LIFECYCLE, Material.LIME_CONCRETE, "&a&lStart the poll",
                            "&7Everyone gets an announcement", "&7and can vote.", "", "&8Needs at least 2 options.")).withSlot(LIFECYCLE)
                    .toBuilder().glow(p.options().size() >= 2).onClick(e -> confirm("editor.confirm-start", "&7Start poll #{id} and announce it?",
                            () -> plugin.service().start(viewer, p))).build());
            case OPEN -> setButton(g.template(MENU + ".end", ItemTemplate.of(LIFECYCLE, Material.RED_CONCRETE, "&c&lEnd the poll now",
                    "&7Voting closes and the result", "&7is announced.")).withSlot(LIFECYCLE).toBuilder()
                    .onClick(e -> confirm("editor.confirm-end", "&7End poll #{id} now?", () -> plugin.service().end(viewer, p))).build());
            case ENDED -> put(LIFECYCLE, item(Material.GRAY_CONCRETE, g.string(MENU + ".ended", "&7This poll has ended"), List.of(), false));
        }
    }

    // ------------------------------------------------------------------ actions

    /** Asks for a text in chat, applies it (true = something changed) and reopens the editor. */
    private void edit(String messageKey, Predicate<String> apply) {
        ask(messageKey, text -> {
            Poll p = plugin.store().get(pollId);
            if (p != null && apply.test(text)) plugin.service().changed(p);
            open();
        }, this::open, "id", pollId);
    }

    private void icon(Poll p, int index) {
        ItemStack hand = viewer.getInventory().getItemInMainHand();
        if (hand.getType().isAir()) {
            plugin.messages().send(viewer, "editor.hold-icon");
            return;
        }
        p.iconOption(index, hand.getType().name());
        plugin.service().changed(p);
    }

    /** Asks "are you sure?", then runs {@code action} and comes back to the editor. */
    private void confirm(String key, String def, Runnable action) {
        confirm(key, def, action, this::open);
    }

    private void confirm(String key, String def, Runnable action, Runnable after) {
        List<String> lore = List.of(Text.apply(plugin.gui().string(MENU + "." + key.substring(key.indexOf('.') + 1), def), "id", pollId));
        new ConfirmGui(plugin, viewer, Text.apply(plugin.gui().string(MENU + ".confirm-title", "&8Are you sure?")), lore,
                () -> {
                    action.run();
                    after.run();
                }, this::open).open();
    }

    private void delete(Poll p) {
        confirm("editor.confirm-delete", "&7Delete poll #{id} and all its votes?", () -> {
            plugin.service().delete(p);
            plugin.messages().send(viewer, "poll.deleted", "id", p.id());
        }, () -> new PollListMenu(plugin, viewer).open());
    }
}
