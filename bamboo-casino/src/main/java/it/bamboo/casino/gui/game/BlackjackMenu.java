package it.bamboo.casino.gui.game;

import it.bamboo.casino.BambooCasino;
import it.bamboo.casino.Game;
import it.bamboo.casino.config.GuiConfig;
import it.bamboo.casino.engine.blackjack.BlackjackRound;
import it.bamboo.casino.engine.blackjack.Hand;
import it.bamboo.casino.engine.cards.Card;
import it.bamboo.casino.engine.cards.Shoe;
import it.bamboo.casino.gui.GameMenu;
import it.bamboo.casino.gui.Icons;
import it.bamboo.casino.session.Timeline;
import it.bamboo.core.gui.GuiButton;
import it.bamboo.core.gui.ItemTemplate;
import it.bamboo.core.util.Numbers;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;

import java.util.List;
import java.util.Locale;

/**
 * Blackjack against the dealer.
 * <pre>
 *  row 0   help  ·  ·  · [status] ·  ·  · rules
 *  row 1   DEALER  c  c  c  c  c  c  c  shoe
 *  row 2   felt
 *  row 3   HAND 1  c  c  c  c  c  c  c  ·
 *  row 4   HAND 2  c  c  c  c  c  c  c  ·     (after a split)
 *  row 5   bet bar + DEAL, or HIT STAND DOUBLE [bet] SPLIT SURRENDER during the round
 * </pre>
 * Cards are replayed from the round's event log: each one lands face down and flips over. A hand waiting for a
 * decision survives closing the menu ({@code /casino} reopens it) until the decision timeout stands for the player.
 */
public final class BlackjackMenu extends GameMenu {

    public static final String MENU = "blackjack-menu";
    private static final int STATUS = 4;
    private static final int DEALER_LABEL = 9;
    private static final int SHOE = 17;
    private static final int[] HAND_LABEL = {27, 36};
    private static final int CARDS_SHOWN = 7;
    private static final int DEAL_TICKS = 8;
    private static final int DEALER_TICKS = 14;

    private BlackjackRound round;
    private double unit;
    /** How many events of the round have been shown. */
    private int played;
    private int dealerShown;
    private final int[] handShown = new int[2];
    private boolean holeShown;
    private Timeline dealing;
    private BukkitTask timeout;

    public BlackjackMenu(BambooCasino plugin, Player viewer) {
        super(plugin, viewer, Game.BLACKJACK, Game.BLACKJACK.id(), plugin.settings().game(Game.BLACKJACK),
                title(plugin, MENU, "&8Blackjack"), 6);
    }

    @Override
    protected void build() {
        GuiConfig g = plugin.gui();
        fillEmpty(GuiButton.filler(0, filler(MENU, Material.BLACK_STAINED_GLASS_PANE)));
        Material felt = g.material(MENU + ".felt", Material.GREEN_STAINED_GLASS_PANE);
        for (int i = 9; i < 45; i++) put(i, Icons.pane(felt));

        setButton(g.template(MENU + ".help", ItemTemplate.of(0, Material.BOOK, "&eHow to play",
                "&7Get closer to &f21 &7than the dealer", "&7without going over.", "",
                "&7Cards 2-10 count their number,", "&7J, Q, K count 10, an ace 1 or 11.", "",
                "&aHit&7: take a card &8· &cStand&7: stop", "&6Double&7: double the bet, one card",
                "&dSplit&7: a pair becomes two hands")).toBuilder().build());
        var rules = plugin.settings().blackjack();
        setButton(g.template(MENU + ".rules", ItemTemplate.of(8, Material.PAPER, "&eTable rules",
                "&7Blackjack pays &f{bj_pays}", "&7Dealer {soft17} &7on soft 17", "&7Decks: &f{decks}",
                "&7Double: {double} &8· &7Split: {split}")).toBuilder(
                "bj_pays", payoutRatio(rules.blackjackPays()), "soft17", rules.dealerHitsSoft17() ? "&chits" : "&astands",
                "decks", rules.decks(), "double", yesNo(rules.allowDouble()), "split", yesNo(rules.allowSplit())).build());
        put(SHOE, Icons.named(Icons.cardBack(plugin), g.string(MENU + ".shoe-name", "&9Shoe"), List.of()));

        drawStatus();
        drawDealer();
        for (int h = 0; h < 2; h++) drawHand(h);

        if (round != null && round.phase() == BlackjackRound.Phase.PLAYER && dealing == null) drawActions();
        else {
            drawBetBar(BOTTOM_BAR);
            playButton(MENU, BOTTOM_BAR.play(), ItemTemplate.of(0, Material.LIME_CONCRETE, "&a&lDEAL", "&7Bet: &e{bet}"), this::deal);
        }
    }

    private static String yesNo(boolean b) {
        return b ? "&ayes" : "&cno";
    }

    private static String payoutRatio(double pays) {
        if (Math.abs(pays - 1.5) < 1e-9) return "3:2";
        if (Math.abs(pays - 1.2) < 1e-9) return "6:5";
        if (Math.abs(pays - 1) < 1e-9) return "1:1";
        return Numbers.format(pays) + ":1";
    }

    // ------------------------------------------------------------------ drawing

    private void drawStatus() {
        GuiConfig g = plugin.gui();
        String key;
        if (round == null) key = "idle";
        else if (dealing != null) key = "dealing";
        else if (round.phase() == BlackjackRound.Phase.PLAYER) key = "your-turn";
        else key = "done";
        ItemTemplate t = g.template(MENU + ".status." + key, switch (key) {
            case "idle" -> ItemTemplate.of(STATUS, Material.CLOCK, "&ePlace your bet", "&7Press &aDEAL &7to start.");
            case "dealing" -> ItemTemplate.of(STATUS, Material.CLOCK, "&eDealing...");
            case "your-turn" -> ItemTemplate.of(STATUS, Material.LIME_DYE, "&a&lYour move", "&7Hand {hand}: &f{total}");
            default -> ItemTemplate.of(STATUS, Material.EMERALD, "{result}", "&7Paid: &f{paid}", "", "&7Press &aDEAL &7to play again.");
        });
        Object[] ph = {"hand", round == null ? 1 : round.activeIndex() + 1,
                "total", round == null || round.phase() != BlackjackRound.Phase.PLAYER ? "-" : totalText(round.activeHand(), round.activeHand().cards().size()),
                "result", resultText(), "paid", round == null || round.phase() != BlackjackRound.Phase.DONE ? "-" : money(round.totalReturnUnits() * unit)};
        setButton(t.withSlot(STATUS).toBuilder(ph).glow("your-turn".equals(key)).build());
    }

    private String resultText() {
        if (round == null || round.phase() != BlackjackRound.Phase.DONE || dealing != null) return "";
        double back = round.totalReturnUnits(), staked = round.totalStakeUnits();
        String k = back > staked + 1e-9 ? "win" : Math.abs(back - staked) < 1e-9 ? "push" : "lose";
        return plugin.gui().string(MENU + ".result." + k, switch (k) {
            case "win" -> "&a&lYou win!";
            case "push" -> "&e&lPush";
            default -> "&c&lDealer wins";
        });
    }

    private void drawDealer() {
        GuiConfig g = plugin.gui();
        Hand d = round == null ? null : round.dealer();
        String total = d == null || dealerShown == 0 ? "-" : holeShown ? totalText(d, dealerShown) : String.valueOf(d.totalOf(1));
        setButton(g.template(MENU + ".dealer", ItemTemplate.of(DEALER_LABEL, Material.SKELETON_SKULL, "&c&lDealer &7· &f{total}"))
                .withSlot(DEALER_LABEL).toBuilder("total", total).build());
        if (d == null) return;
        List<Card> cards = d.cards();
        int shown = Math.min(dealerShown, cards.size());
        int from = Math.max(0, shown - CARDS_SHOWN);
        for (int i = from; i < shown; i++) {
            boolean hidden = i == 1 && !holeShown;
            put(DEALER_LABEL + 1 + (i - from), hidden ? Icons.cardBack(plugin) : Icons.card(plugin, cards.get(i)));
        }
    }

    private void drawHand(int h) {
        GuiConfig g = plugin.gui();
        int label = HAND_LABEL[h];
        if (round == null || h >= round.hands().size()) {
            if (h == 0) setButton(g.template(MENU + ".hand-empty", ItemTemplate.of(0, Material.WHITE_STAINED_GLASS_PANE, "&7Your hand"))
                    .withSlot(label).toBuilder().build());
            return;
        }
        Hand hand = round.hands().get(h);
        int shown = Math.min(handShown[h], hand.cards().size());
        String state;
        Material m;
        if (round.phase() == BlackjackRound.Phase.DONE && dealing == null) {
            BlackjackRound.Outcome o = round.outcome(h);
            state = o.name().toLowerCase(Locale.ROOT);
            m = switch (o) {
                case BLACKJACK, WIN -> Material.LIME_STAINED_GLASS_PANE;
                case PUSH -> Material.YELLOW_STAINED_GLASS_PANE;
                default -> Material.RED_STAINED_GLASS_PANE;
            };
        } else if (round.phase() == BlackjackRound.Phase.PLAYER && round.activeIndex() == h && dealing == null) {
            state = "active";
            m = Material.LIGHT_BLUE_STAINED_GLASS_PANE;
        } else {
            state = "waiting";
            m = Material.WHITE_STAINED_GLASS_PANE;
        }
        String stateText = g.string(MENU + ".hand-state." + state, switch (state) {
            case "blackjack" -> "&6&lBLACKJACK!";
            case "win" -> "&aWin";
            case "push" -> "&ePush";
            case "lose" -> "&cLose";
            case "bust" -> "&cBust";
            case "surrender" -> "&7Surrendered";
            case "active" -> "&b▶ Your move";
            default -> "";
        });
        String name = g.string(MENU + ".hand-name", "&fHand {hand} &7· &f{total}")
                .replace("{hand}", String.valueOf(h + 1)).replace("{total}", shown == 0 ? "-" : totalText(hand, shown));
        put(label, Icons.named(new ItemStack(m), name, List.of(stateText,
                "&7Bet: &f" + money(unit * hand.stakeUnits()) + (hand.doubled() ? " &6(doubled)" : "")), 1, "active".equals(state), 0));
        int from = Math.max(0, shown - CARDS_SHOWN);
        for (int i = from; i < shown; i++) put(label + 1 + (i - from), Icons.card(plugin, hand.cards().get(i)));
    }

    /** "15", "soft 17" (only for the cards already shown). */
    private String totalText(Hand hand, int shown) {
        if (shown >= hand.cards().size()) {
            int t = hand.total();
            if (hand.blackjack()) return "21";
            return hand.soft() && t < 21 ? plugin.gui().string(MENU + ".soft", "soft ") + t : String.valueOf(t);
        }
        return String.valueOf(hand.totalOf(shown));
    }

    private void drawActions() {
        GuiConfig g = plugin.gui();
        Object[] ph = with(betPlaceholders(), "unit", money(unit));
        setButton(g.template(MENU + ".hit", ItemTemplate.of(46, Material.LIME_CONCRETE, "&a&lHIT", "&7Take another card."))
                .toBuilder(ph).onClick(e -> act(Action.HIT)).build());
        setButton(g.template(MENU + ".stand", ItemTemplate.of(47, Material.RED_CONCRETE, "&c&lSTAND", "&7Keep this hand."))
                .toBuilder(ph).onClick(e -> act(Action.STAND)).build());
        if (round.canDouble()) {
            setButton(g.template(MENU + ".double", ItemTemplate.of(48, Material.GOLD_BLOCK, "&6&lDOUBLE",
                    "&7Bet &f{unit} &7more, take exactly", "&7one card and stand.")).toBuilder(ph).onClick(e -> act(Action.DOUBLE)).build());
        }
        setButton(g.template(MENU + ".bet-info", ItemTemplate.of(49, Material.GOLD_INGOT, "&6Bet: &e{unit}", "&7Balance: &f{balance}"))
                .toBuilder(ph).build());
        if (round.canSplit()) {
            setButton(g.template(MENU + ".split", ItemTemplate.of(50, Material.SHEARS, "&d&lSPLIT",
                    "&7Bet &f{unit} &7more and play", "&7the pair as two hands.")).toBuilder(ph).onClick(e -> act(Action.SPLIT)).build());
        }
        if (round.canSurrender()) {
            setButton(g.template(MENU + ".surrender", ItemTemplate.of(51, Material.WHITE_BANNER, "&7&lSURRENDER",
                    "&7Give up this hand and get", "&7half of the bet back.")).toBuilder(ph).onClick(e -> act(Action.SURRENDER)).build());
        }
        setButton(g.template(MENU + ".timer", ItemTemplate.of(53, Material.CLOCK, "&7Take your time",
                "&8Closing the menu keeps the hand;", "&8/casino brings you back.", "&8After {seconds}s you stand.")).toBuilder(
                with(ph, "seconds", plugin.settings().decisionTimeoutSeconds())).build());
    }

    // ------------------------------------------------------------------ the round

    private enum Action {HIT, STAND, DOUBLE, SPLIT, SURRENDER}

    private void deal() {
        if (roundRunning()) return;
        if (!settings.enabled()) {
            plugin.messages().send(viewer, "game.disabled", "game", tableName());
            return;
        }
        if (startRound(bet) == null) {
            refresh();
            return;
        }
        unit = stake.amount();
        round = new BlackjackRound(plugin.settings().blackjack(), Shoe.shuffled(plugin.settings().blackjack().decks(), plugin.rng()));
        round.deal();
        played = 0;
        dealerShown = 0;
        handShown[0] = handShown[1] = 0;
        holeShown = false;
        playEvents();
    }

    private void act(Action a) {
        if (round == null || dealing != null || round.phase() != BlackjackRound.Phase.PLAYER || stake == null) return;
        switch (a) {
            case HIT -> round.hit();
            case STAND -> round.stand();
            case DOUBLE -> {
                if (!round.canDouble() || !plugin.bank().raise(viewer, stake, unit)) {
                    sound("error");
                    return;
                }
                round.doubleDown();
            }
            case SPLIT -> {
                if (!round.canSplit() || !plugin.bank().raise(viewer, stake, unit)) {
                    sound("error");
                    return;
                }
                round.split();
            }
            case SURRENDER -> round.surrender();
        }
        cancelTimeout();
        playEvents();
    }

    /** Animates every event not shown yet; then settles, or waits for the next decision. */
    private void playEvents() {
        Timeline t = new Timeline();
        List<BlackjackRound.Event> events = round.events();
        boolean revealed = false;
        for (int i = played; i < events.size(); i++) {
            BlackjackRound.Event ev = events.get(i);
            int delay = i == played ? 4 : ev.hand() == BlackjackRound.DEALER && revealed ? DEALER_TICKS : DEAL_TICKS;
            if (ev.kind() == BlackjackRound.Event.Kind.REVEAL_HOLE) revealed = true;
            t.then(delay, () -> {
                apply(ev);
                sound("card", ev.hand() == BlackjackRound.DEALER ? 0.9f : 1.2f);
                if (isWatching()) refresh();
            });
        }
        int last = events.size();
        t.pause(4).onDone(() -> {
            // Skipped (menu closed): show every card at once.
            while (played < last) apply(events.get(played));
            dealing = null;
            if (round.phase() == BlackjackRound.Phase.DONE) {
                settle(round.totalReturnUnits() * unit);
            } else {
                startTimeout();
            }
            if (isWatching()) refresh();
        });
        dealing = t;
        refresh();
        animate(t);
    }

    private void apply(BlackjackRound.Event ev) {
        switch (ev.kind()) {
            case DEAL, DEAL_HOLE -> {
                if (ev.hand() == BlackjackRound.DEALER) dealerShown++;
                else handShown[ev.hand()]++;
            }
            case REVEAL_HOLE -> holeShown = true;
            case SPLIT -> {
                handShown[0] = 1;
                handShown[1] = 1;
            }
        }
        played++;
    }

    private void startTimeout() {
        cancelTimeout();
        timeout = plugin.tasks().later(() -> {
            timeout = null;
            if (round == null || round.phase() != BlackjackRound.Phase.PLAYER || dealing != null) return;
            plugin.messages().send(viewer, "blackjack.timed-out");
            round.standAll();
            playEvents();
        }, plugin.settings().decisionTimeoutSeconds() * 20L);
    }

    private void cancelTimeout() {
        if (timeout != null) {
            timeout.cancel();
            timeout = null;
        }
    }

    @Override
    protected void onClosedMidRound() {
        // Skip the dealing animation; a hand that still needs a decision waits for the player.
        if (dealing != null) {
            Timeline t = dealing;
            plugin.animator().stop(t);
            t.finish();
        }
        if (stake != null && round != null && round.phase() == BlackjackRound.Phase.PLAYER) {
            plugin.messages().send(viewer, "blackjack.waiting", "seconds", plugin.settings().decisionTimeoutSeconds());
        }
    }

    @Override
    public void endNow() {
        if (dealing != null) {
            Timeline t = dealing;
            plugin.animator().stop(t);
            t.finish(); // may start a decision timeout, cancelled right below
        }
        cancelTimeout();
        if (stake != null && round != null && round.phase() == BlackjackRound.Phase.PLAYER) {
            round.standAll();
            while (played < round.events().size()) apply(round.events().get(played));
            settle(round.totalReturnUnits() * unit);
        }
        super.endNow();
    }
}
