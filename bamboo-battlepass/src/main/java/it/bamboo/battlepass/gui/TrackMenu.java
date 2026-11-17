package it.bamboo.battlepass.gui;

import it.bamboo.battlepass.BambooBattlepass;
import it.bamboo.battlepass.config.GuiConfig;
import it.bamboo.battlepass.gui.admin.PassEditorMenu;
import it.bamboo.battlepass.gui.admin.RewardEditorMenu;
import it.bamboo.battlepass.model.Lane;
import it.bamboo.battlepass.model.Pass;
import it.bamboo.battlepass.model.PassProgress;
import it.bamboo.battlepass.model.Reward;
import it.bamboo.battlepass.model.RewardState;
import it.bamboo.battlepass.model.XpCurve;
import it.bamboo.battlepass.service.RewardService;
import it.bamboo.battlepass.util.Dates;
import it.bamboo.core.BambooCore;
import it.bamboo.core.gui.BambooGui;
import it.bamboo.core.gui.ConfirmGui;
import it.bamboo.core.gui.GuiButton;
import it.bamboo.core.gui.ItemTemplate;
import it.bamboo.core.text.Text;
import it.bamboo.core.util.Numbers;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * The battle pass track: one column per level, premium rewards on top, the level bar in the middle, free rewards below.
 * <pre>
 *  row 0   help  ·  ·  · [player] ·  ·  · season
 *  row 1   PREM  P  P  P  P  P  P  P  PREM
 *  row 2    ◀    ▓  ▓  ▒  ░  ░  ░  ░   ▶
 *  row 3   FREE  F  F  F  F  F  F  F  FREE
 *  row 4   ·  · jump · claim-all · premium · close
 * </pre>
 * The same menu in edit mode is the admin's reward editor: admins see exactly the layout players get, and clicking a
 * reward slot opens {@link RewardEditorMenu}. The pass and the player's data are looked up on every build.
 */
public final class TrackMenu extends BambooGui<BambooBattlepass> {

    public static final String MENU = "track-menu";
    public static final int COLUMNS = 7;
    private static final int PREMIUM_ROW = 9;
    private static final int LEVEL_ROW = 18;
    private static final int FREE_ROW = 27;

    private final String passId;
    private final boolean editMode;
    /** -1 until the first build picks the page with the next interesting level. */
    private int page;

    private TrackMenu(BambooBattlepass plugin, Player viewer, String passId, int page, boolean editMode) {
        super(plugin, viewer, title(plugin, passId, editMode), 5);
        this.passId = passId;
        this.page = page;
        this.editMode = editMode;
    }

    /** The player's own track, opened on the first claimable reward (or the level they are working on). */
    public static TrackMenu forPlayer(BambooBattlepass plugin, Player viewer, String passId) {
        return new TrackMenu(plugin, viewer, passId, -1, false);
    }

    static TrackMenu forPlayer(BambooBattlepass plugin, Player viewer, String passId, int page) {
        return new TrackMenu(plugin, viewer, passId, page, false);
    }

    /** Edit mode for {@code /bp admin}. */
    public static TrackMenu forEditor(BambooBattlepass plugin, Player viewer, String passId, int page) {
        return new TrackMenu(plugin, viewer, passId, Math.max(0, page), true);
    }

    private static String title(BambooBattlepass plugin, String passId, boolean editMode) {
        Pass p = plugin.passes().get(passId);
        String name = p == null ? passId : p.name();
        if (editMode) return "&4&lRewards: &r" + name;
        return Text.apply(plugin.gui().string(MENU + ".title", "&8{pass}"), "pass", name);
    }

    @Override
    protected void build() {
        Pass pass = plugin.passes().get(passId);
        if (pass == null) {
            abort(plugin.messages().get("pass.not-found", "input", passId));
            return;
        }
        Instant now = Instant.now();
        if (!editMode && !plugin.passes().isVisible(pass, now)) {
            abort(plugin.messages().get("pass.not-available", "pass", pass.name()));
            return;
        }
        GuiConfig g = plugin.gui();
        PassProgress progress = editMode ? new PassProgress() : plugin.players().get(viewer.getUniqueId()).progress(pass.id());
        XpCurve.Progress prog = plugin.progress().progress(pass, progress);
        boolean premium = !editMode && plugin.progress().hasPremium(viewer, pass, progress);
        List<RewardService.Slot> claimable = editMode ? List.of() : plugin.rewards().claimable(viewer, pass);

        int pages = (pass.levels() + COLUMNS - 1) / COLUMNS;
        if (page < 0) page = defaultPage(pass, prog, claimable);
        page = Math.max(0, Math.min(pages - 1, page));

        Object[] ph = placeholders(pass, prog, premium, claimable.size(), now, pages);

        // ---- the track
        for (int col = 0; col < COLUMNS; col++) {
            int level = page * COLUMNS + col + 1;
            if (level > pass.levels()) break;
            for (Lane lane : Lane.values()) {
                int slot = (lane == Lane.PREMIUM ? PREMIUM_ROW : FREE_ROW) + 1 + col;
                if (editMode) {
                    setButton(editButton(pass, level, lane, slot));
                } else {
                    RewardState state = plugin.rewards().state(pass, progress, level, lane, prog.level(), premium);
                    setButton(rewardButton(pass, level, lane, state, slot, ph));
                }
            }
            setButton(levelButton(pass, level, prog, LEVEL_ROW + 1 + col, ph));
        }
        ItemTemplate premiumLabel = g.template(MENU + ".premium-label", ItemTemplate.of(0, Material.ORANGE_STAINED_GLASS_PANE, "&6&lPREMIUM", "&7Premium: {premium}"));
        ItemTemplate freeLabel = g.template(MENU + ".free-label", ItemTemplate.of(0, Material.WHITE_STAINED_GLASS_PANE, "&f&lFREE"));
        setButton(premiumLabel.withSlot(PREMIUM_ROW).toBuilder(ph).build());
        setButton(premiumLabel.withSlot(PREMIUM_ROW + 8).toBuilder(ph).build());
        setButton(freeLabel.withSlot(FREE_ROW).toBuilder(ph).build());
        setButton(freeLabel.withSlot(FREE_ROW + 8).toBuilder(ph).build());

        // ---- page arrows (shift-click jumps to the first / last page)
        if (page > 0) {
            setButton(g.template(MENU + ".previous", ItemTemplate.of(0, Material.ARROW, "&e← Previous levels", "&7Shift-click: first levels"))
                    .withSlot(LEVEL_ROW).toBuilder(ph)
                    .onLeft(e -> turn(page - 1)).onShiftLeft(e -> turn(0)).build());
        }
        if (page < pages - 1) {
            setButton(g.template(MENU + ".next", ItemTemplate.of(0, Material.SPECTRAL_ARROW, "&eNext levels →", "&7Shift-click: last levels"))
                    .withSlot(LEVEL_ROW + 8).toBuilder(ph)
                    .onLeft(e -> turn(page + 1)).onShiftLeft(e -> turn(pages - 1)).build());
        }

        if (editMode) buildEditorBar(pass, ph);
        else buildPlayerBar(pass, premium, claimable, ph);

        Material filler = g.filler(MENU, Material.BLACK_STAINED_GLASS_PANE);
        fillEmpty(GuiButton.filler(0, filler));
    }

    private void turn(int newPage) {
        page = newPage;
        refresh();
    }

    /** First claimable reward, else the level being worked on. */
    private static int defaultPage(Pass pass, XpCurve.Progress prog, List<RewardService.Slot> claimable) {
        int level = claimable.isEmpty() ? Math.min(pass.levels(), prog.level() + 1) : claimable.get(0).level();
        return (Math.max(1, level) - 1) / COLUMNS;
    }

    // ------------------------------------------------------------------ header and bottom bar

    private void buildPlayerBar(Pass pass, boolean premium, List<RewardService.Slot> claimable, Object[] ph) {
        GuiConfig g = plugin.gui();
        setButton(g.template(MENU + ".help", ItemTemplate.of(0, Material.BOOK, "&eHow it works",
                        "&7Earn XP to level up.", "&7Each level unlocks a free reward", "&7and a premium reward.", "",
                        "&7Click a glowing reward to claim it.", "&7Right-click any reward to see", "&7everything it gives."))
                .toBuilder(ph).build());
        setButton(g.template(MENU + ".player", ItemTemplate.of(4, Material.PLAYER_HEAD, "&e{player}",
                        "&7Level: &f{level}&7/&f{max_level}", "&7{bar} &f{percent}%", "&7XP: &f{xp}&7/&f{xp_needed}", "",
                        "&7Premium: {premium}", "&7Rewards to claim: &f{claimable}"))
                .toBuilder(ph).skullOwner(viewer).build());
        setButton(g.template(MENU + ".season", ItemTemplate.of(8, Material.CLOCK, "&6{pass}",
                        "&7Status: {status}", "&7Ends in: &f{time_left}"))
                .toBuilder(ph).build());

        setButton(g.template(MENU + ".jump", ItemTemplate.of(38, Material.COMPASS, "&eGo to my level", "&7You are level &f{level}&7."))
                .toBuilder(ph).onClick(e -> {
                    page = -1; // the next build picks the page again
                    refresh();
                }).build());
        setButton(g.template(MENU + ".claim-all", ItemTemplate.of(40, Material.HOPPER, "&aClaim all", "&7Rewards ready: &f{claimable}"))
                .toBuilder(ph).glow(!claimable.isEmpty()).onClick(e -> {
                    // Looked up again: after a reload the pass from this build may be outdated.
                    Pass current = plugin.passes().get(passId);
                    if (current != null) plugin.rewards().claimAll(viewer, current);
                    refresh();
                }).build());

        if (premium) {
            setButton(g.template(MENU + ".premium-active", ItemTemplate.of(42, Material.NETHER_STAR, "&6Premium active",
                    "&7You get every premium reward.")).toBuilder(ph).glow(true).build());
        } else if (!pass.premiumPrice().isFree() && pass.status(Instant.now()) == Pass.Status.ACTIVE) {
            setButton(g.template(MENU + ".premium-buy", ItemTemplate.of(42, Material.GOLD_INGOT, "&6Unlock premium",
                            "&7Price:", "{costs}", "", "&e▶ Click to buy"))
                    .toBuilder(ph).onClick(e -> confirmPremium(pass)).build());
        } else {
            setButton(g.template(MENU + ".premium-store", ItemTemplate.of(42, Material.GOLD_NUGGET, "&6Premium",
                    "&7Premium is available", "&7from the server store.")).toBuilder(ph).build());
        }
        setButton(g.template(MENU + ".close", ItemTemplate.of(44, Material.BARRIER, "&cClose")).toBuilder(ph)
                .onClick(e -> close()).build());
    }

    private void confirmPremium(Pass pass) {
        String costs = String.join("&7, ", pass.premiumPrice().describe(BambooCore.get().currencies()));
        int keep = page;
        Runnable reopen = () -> forPlayer(plugin, viewer, passId, keep).open();
        navigate(() -> new ConfirmGui(plugin, viewer, plugin.messages().get("premium.confirm-title", "pass", pass.name()),
                plugin.messages().lines("premium.confirm-lore", "pass", pass.name(), "costs", costs),
                () -> {
                    Pass current = plugin.passes().get(passId);
                    // Never charge a price the player didn't see (an admin may have changed it meanwhile).
                    if (current != null && !current.premiumPrice().equals(pass.premiumPrice())) {
                        plugin.messages().send(viewer, "premium.price-changed");
                    } else if (current != null) {
                        plugin.progress().buyPremium(viewer, current);
                    }
                    reopen.run();
                }, reopen));
    }

    private void buildEditorBar(Pass pass, Object[] ph) {
        setButton(GuiButton.builder().material(Material.BOOK).name("&eEditing &r" + pass.name())
                .lore("&7This is the menu players see.", "&7Click any reward slot (top or bottom", "&7row) to edit it.", "",
                        "&7Levels: &f" + pass.levels() + " &8(change in the pass settings)")
                .slot(40).build());
        setButton(GuiButton.backButton(36, e -> navigate(() -> new PassEditorMenu(plugin, viewer, passId))));
        setButton(GuiButton.closeButton(44));
    }

    // ------------------------------------------------------------------ track buttons

    private GuiButton levelButton(Pass pass, int level, XpCurve.Progress prog, int slot, Object[] ph) {
        GuiConfig g = plugin.gui();
        ItemTemplate t;
        if (editMode || level > prog.level() + 1) {
            t = g.template(MENU + ".level-locked", ItemTemplate.of(0, Material.GRAY_STAINED_GLASS_PANE, "&7Level {level}",
                    "&7Total XP needed: &f{xp_to_reach}"));
        } else if (level <= prog.level()) {
            t = g.template(MENU + ".level-reached", ItemTemplate.of(0, Material.LIME_STAINED_GLASS_PANE, "&aLevel {level}", "&7Reached"));
        } else {
            t = g.template(MENU + ".level-current", ItemTemplate.of(0, Material.YELLOW_STAINED_GLASS_PANE, "&eLevel {level}",
                    "&7{bar} &f{percent}%", "&7XP: &f{xp}&7/&f{xp_needed}"));
        }
        Object[] all = with(ph, "level", level, "xp_to_reach", Numbers.format(pass.curve().totalFor(level)),
                "xp_for_level", Numbers.format(pass.curve().required(level)));
        // Item amounts above 64 don't display reliably, so higher levels only show the number in the name.
        return t.withSlot(slot).toBuilder(all).amount(level <= 64 ? level : 1).build();
    }

    private GuiButton rewardButton(Pass pass, int level, Lane lane, RewardState state, int slot, Object[] ph) {
        GuiConfig g = plugin.gui();
        Reward reward = pass.reward(level, lane);
        if (state == RewardState.NONE) {
            return g.template(MENU + ".no-reward", ItemTemplate.of(0, Material.LIGHT_GRAY_STAINED_GLASS_PANE, "&8No reward"))
                    .withSlot(slot).toBuilder(with(ph, "level", level)).build();
        }
        String rewardName = plugin.rewards().displayName(reward);
        Object[] all = with(ph, "level", level, "reward", rewardName, "lane", lane.key());
        int keep = page;
        Runnable preview = () -> navigate(() -> new RewardPreviewMenu(plugin, viewer, passId, level, lane, keep));

        if (state == RewardState.CLAIMED) {
            return g.template(MENU + ".claimed", ItemTemplate.of(0, Material.LIME_STAINED_GLASS_PANE, "&a✔ {reward}",
                            "&7Claimed.", "", "&7Right-click to see what it gave."))
                    .withSlot(slot).toBuilder(all).onRight(e -> preview.run()).build();
        }

        List<String> lore = new ArrayList<>();
        ItemStack icon = plugin.rewards().icon(reward);
        GuiButton.Builder b = GuiButton.builder().slot(slot);
        if (icon != null) {
            ItemMeta meta = icon.getItemMeta();
            if (meta != null && meta.hasLore() && meta.getLore() != null) lore.addAll(meta.getLore());
            b.customItem(icon).amount(displayAmount(icon)).hideExtras(false);
            if (reward.name() != null) b.name(reward.name());
        } else {
            ItemTemplate def = g.template(MENU + ".default-icon", ItemTemplate.of(0, Material.CHEST, "{reward}"));
            b.material(def.material()).name(Text.apply(def.name(), all));
            if (def.customModelData() != 0) b.customModelData(def.customModelData());
        }
        lore.addAll(plugin.rewards().describe(reward));
        lore.addAll(Text.applyLines(g.lines(MENU + ".reward-lore." + stateKey(state)), all));
        b.lore(lore).glow(state == RewardState.CLAIMABLE);

        return b.onLeft(e -> {
                    Pass current = plugin.passes().get(passId);
                    if (current == null) return;
                    plugin.rewards().claim(viewer, current, level, lane);
                    refresh();
                })
                .onRight(e -> preview.run())
                .build();
    }

    /** Stack size shown on an icon: what the reward gives, capped at one full stack. */
    public static int displayAmount(ItemStack icon) {
        return Math.max(1, Math.min(icon.getAmount(), icon.getMaxStackSize()));
    }

    private static String stateKey(RewardState state) {
        return switch (state) {
            case LOCKED -> "locked";
            case PREMIUM_REQUIRED -> "premium-required";
            case CLAIMABLE -> "claimable";
            case CLAIMED -> "claimed";
            case NONE -> "none";
        };
    }

    private GuiButton editButton(Pass pass, int level, Lane lane, int slot) {
        Reward reward = pass.reward(level, lane);
        int keep = page;
        GuiButton.Builder b = GuiButton.builder().slot(slot)
                .onClick(e -> navigate(() -> new RewardEditorMenu(plugin, viewer, passId, level, lane, keep)));
        String where = "&7Level &f" + level + " &8· &7" + (lane == Lane.PREMIUM ? "&6Premium" : "&fFree");
        if (reward == null || reward.isBlank()) {
            return b.material(Material.LIGHT_GRAY_STAINED_GLASS_PANE).name("&8Empty")
                    .lore(where, "", "&a▶ Click to add a reward").build();
        }
        List<String> lore = new ArrayList<>();
        lore.add(where);
        lore.addAll(plugin.rewards().describe(reward));
        if (!reward.commands().isEmpty()) lore.add("&7Commands: &f" + reward.commands().size());
        if (reward.isEmpty()) lore.add("&c⚠ Gives nothing yet");
        lore.add("");
        lore.add("&a▶ Click to edit");
        ItemStack icon = plugin.rewards().icon(reward);
        if (icon != null) b.customItem(icon).amount(displayAmount(icon)).hideExtras(false);
        else b.material(Material.CHEST);
        return b.name(plugin.rewards().displayName(reward)).lore(lore).build();
    }

    // ------------------------------------------------------------------ placeholders

    private Object[] placeholders(Pass pass, XpCurve.Progress prog, boolean premium, int claimable, Instant now, int pages) {
        GuiConfig g = plugin.gui();
        String costLine = g.string("cost-line", "&8 • &f{cost}");
        String costs = pass.premiumPrice().describe(BambooCore.get().currencies()).stream()
                .map(c -> Text.apply(costLine, "cost", c)).collect(Collectors.joining("\n"));
        return new Object[]{
                "player", viewer.getName(),
                "pass", pass.name(),
                "level", prog.level(),
                "max_level", pass.levels(),
                "xp", Numbers.format(prog.xpInLevel()),
                "xp_needed", prog.maxed() ? "-" : Numbers.format(prog.xpForLevel()),
                "percent", prog.percent(),
                "bar", bar(prog),
                "premium", g.string("premium-status." + (premium ? "active" : "locked"), premium ? "&aActive" : "&cNot owned"),
                "claimable", claimable,
                "status", MenuText.status(plugin, pass, now),
                "time_left", MenuText.timeLeft(plugin, pass, now),
                "end", pass.end() == null ? "-" : Dates.format(pass.end(), plugin.settings().zone()),
                "page", page + 1,
                "pages", pages,
                "costs", costs.isEmpty() ? plugin.messages().get("economy.free") : costs,
        };
    }

    private String bar(XpCurve.Progress prog) {
        GuiConfig g = plugin.gui();
        int length = Math.max(1, Math.min(40, g.number("progress-bar.length", 10)));
        int filled = prog.percent() * length / 100;
        String on = g.string("progress-bar.filled", "&a▮");
        String off = g.string("progress-bar.empty", "&7▮");
        return on.repeat(filled) + off.repeat(length - filled);
    }

    private static Object[] with(Object[] base, Object... more) {
        // Text.apply replaces pairs in order, so the first pair for a key wins: the specific ones go in front
        // ({level} on a level button is that column's level, not the player's).
        Object[] out = new Object[base.length + more.length];
        System.arraycopy(more, 0, out, 0, more.length);
        System.arraycopy(base, 0, out, more.length, base.length);
        return out;
    }

    public String passId() {
        return passId;
    }
}
