package it.bamboo.casino.gui.game;

import it.bamboo.casino.BambooCasino;
import it.bamboo.casino.Game;
import it.bamboo.casino.config.CasinoSettings;
import it.bamboo.casino.engine.blackjack.BlackjackRound;
import it.bamboo.casino.engine.blackjack.Hand;
import it.bamboo.casino.engine.cards.Card;
import it.bamboo.casino.engine.cards.PlayerShoe;
import it.bamboo.casino.engine.cards.Shoe;
import it.bamboo.casino.gui.GameMenu;
import it.bamboo.casino.gui.Icons;
import it.bamboo.casino.session.Timeline;
import it.bamboo.core.gui.GuiButton;
import it.bamboo.core.gui.GuiConfig;
import it.bamboo.core.gui.ItemTemplate;
import it.bamboo.core.text.Text;
import it.bamboo.core.util.Numbers;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.BitSet;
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
 * Totals are the stack sizes: the status dye shows the hand being played, each hand's pane its own total and the
 * dealer's skull what the dealer shows. Cards are replayed from the round's event log; when the dealer's last card
 * decides the round, it lands face down and turns over after a few beats. The player's cards land face down and they
 * click them to turn them over ({@code click-to-reveal}): the round waits for that before the next decision and before
 * the dealer's turn. The shoe is the player's own and carries over between rounds ({@link PlayerShoe}). A hand waiting
 * for a decision survives closing the menu ({@code /casino} reopens it, every card face up) until the decision timeout
 * stands for the player.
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
    /** Ticks between two beats of the suspense before the dealer's last card turns over. */
    private static final int BEAT_TICKS = 10;

    private BlackjackRound round;
    private double unit;
    /** How many events of the round have been shown. */
    private int played;
    private int dealerShown;
    private final int[] handShown = new int[2];
    private boolean holeShown;
    /** A dealer card lying face down until the suspense is over (-1 = none). */
    private int dealerFaceDown = -1;
    /** Player cards lying face down until the player clicks them, per hand (bit = card index). */
    private final BitSet[] faceDown = {new BitSet(), new BitSet()};
    private Timeline dealing;
    private BukkitTask timeout;

    public BlackjackMenu(BambooCasino plugin, Player viewer) {
        super(plugin, viewer, Game.BLACKJACK, Game.BLACKJACK.id(), plugin.settings().game(Game.BLACKJACK),
                title(plugin, MENU, "&8Blackjack"), 6);
    }

    @Override
    protected void build() {
        GuiConfig g = plugin.gui();
        fillEmpty(filler(MENU, Material.BLACK_STAINED_GLASS_PANE));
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
        drawShoe();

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
        else if (anyFaceDown()) key = "reveal";
        else if (dealing != null) key = "dealing";
        else if (round.phase() == BlackjackRound.Phase.PLAYER) key = "your-turn";
        else key = "done";
        ItemTemplate t = g.template(MENU + ".status." + key, switch (key) {
            case "idle" -> ItemTemplate.of(STATUS, Material.CLOCK, "&ePlace your bet", "&7Press &aDEAL &7to start.");
            case "dealing" -> ItemTemplate.of(STATUS, Material.CLOCK, "&eDealing...");
            case "reveal" -> ItemTemplate.of(STATUS, Material.ENDER_EYE, "&e&lTurn your cards over",
                    "&7Click your cards lying", "&7face down to see them.");
            case "your-turn" -> ItemTemplate.of(STATUS, Material.LIME_DYE, "&a&lYour move", "&7Hand {hand}: &f{total}");
            default -> ItemTemplate.of(STATUS, Material.EMERALD, "{result}", "&7Paid: &f{paid}", "", "&7Press &aDEAL &7to play again.");
        });
        Object[] ph = {"hand", round == null ? 1 : round.activeIndex() + 1,
                "total", round == null || round.phase() != BlackjackRound.Phase.PLAYER ? "-" : totalText(round.activeHand().cards()),
                "result", resultText(), "paid", round == null || round.phase() != BlackjackRound.Phase.DONE ? "-" : money(round.totalReturnUnits() * unit)};
        GuiButton.Builder b = t.withSlot(STATUS).toBuilder(ph).glow("your-turn".equals(key) || "reveal".equals(key));
        // The stack shows the total of the hand being played, readable without hovering.
        if ("your-turn".equals(key)) b.amount(round.activeHand().total());
        setButton(b.build());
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
        int faceUp = d == null ? 0 : dealerFaceUp();
        String total = faceUp == 0 ? "-" : faceUp >= d.cards().size() ? totalText(d.cards()) : String.valueOf(d.totalOf(faceUp));
        // The skull's stack is what the dealer shows: the up card until the hole card turns over, then the hand.
        setButton(g.template(MENU + ".dealer", ItemTemplate.of(DEALER_LABEL, Material.SKELETON_SKULL, "&c&lDealer &7· &f{total}"))
                .withSlot(DEALER_LABEL).toBuilder("total", total).amount(faceUp == 0 ? 1 : d.totalOf(faceUp)).build());
        if (d == null) return;
        List<Card> cards = d.cards();
        int shown = Math.min(dealerShown, cards.size());
        int from = Math.max(0, shown - CARDS_SHOWN);
        for (int i = from; i < shown; i++) {
            boolean hidden = (i == 1 && !holeShown) || i == dealerFaceDown;
            put(DEALER_LABEL + 1 + (i - from), hidden ? Icons.cardBack(plugin) : Icons.card(plugin, cards.get(i)));
        }
    }

    /** Dealer cards lying face up: only the first until the hole card turns over, never one still face down. */
    private int dealerFaceUp() {
        if (!holeShown) return Math.min(1, dealerShown);
        return dealerFaceDown >= 0 ? Math.min(dealerShown, dealerFaceDown) : dealerShown;
    }

    /** The player's shoe: cards left (the stack is the decks left), its size and when it is reshuffled. */
    private void drawShoe() {
        GuiConfig g = plugin.gui();
        PlayerShoe ps = plugin.shoe(viewer.getUniqueId());
        Shoe s = ps.shoe();
        int decks = s != null ? s.decks() : plugin.settings().blackjack().decks();
        int total = decks * 52;
        // Cards already drawn for this round but not on the table yet are still "in the shoe" for the player.
        int left = s == null ? total : Math.min(total, s.remaining() + drawnNotShown());
        CasinoSettings.ShoeRules rules = plugin.settings().shoe();
        Object[] ph = {"cards", left, "total", total, "decks", decks, "cut", Numbers.format(rules.cutCard() * 100)};
        List<String> lore = new ArrayList<>(Text.applyLines(g.lines(MENU + ".shoe-lore", List.of(
                "&7{decks} decks shuffled together.", "&7Cards left: &f{cards}&7/&f{total}", "",
                "&7A new shoe comes when &f{cut}%", "&7of it is dealt (the cut card).")), ph));
        if (rules.reshuffleOnRaise()) lore.add(g.string(MENU + ".shoe-raise", "&7Raising your bet also gets a new one."));
        String note = round == null ? "" : switch (ps.lastShuffle()) {
            case NEW -> g.string(MENU + ".shoe-new", "&eNew shoe.");
            case CUT_CARD -> g.string(MENU + ".shoe-cut", "&eThe cut card came out: new shoe.");
            case BET_RAISED -> g.string(MENU + ".shoe-raised", "&eYou raised your bet: new shoe.");
            case NONE -> "";
        };
        if (!note.isEmpty()) {
            lore.add("");
            lore.add(note);
        }
        String name = Text.apply(g.string(MENU + ".shoe-name", "&9Shoe &7· &f{cards} cards"), ph);
        put(SHOE, Icons.named(Icons.cardBack(plugin), name, lore, Math.max(1, (left + 51) / 52), false, 0));
    }

    /** Cards the round has taken from the shoe that the animation hasn't put on the table yet. */
    private int drawnNotShown() {
        if (round == null) return 0;
        int drawn = round.dealer().cards().size(), shown = dealerShown;
        for (int h = 0; h < round.hands().size(); h++) {
            drawn += round.hands().get(h).cards().size();
            shown += h < handShown.length ? handShown[h] : 0;
        }
        return Math.max(0, drawn - shown);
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
        List<Card> up = faceUp(h);
        boolean active = round.phase() == BlackjackRound.Phase.PLAYER && round.activeIndex() == h && dealing == null;
        String state;
        Material m;
        if (round.phase() == BlackjackRound.Phase.DONE && dealing == null) {
            BlackjackRound.Outcome o = round.outcome(h);
            state = o.name().toLowerCase(Locale.ROOT);
            m = switch (o) {
                case BLACKJACK, WIN -> handColor("win", Material.LIME_STAINED_GLASS_PANE);
                case PUSH -> handColor("push", Material.YELLOW_STAINED_GLASS_PANE);
                default -> handColor("lose", Material.RED_STAINED_GLASS_PANE);
            };
        } else {
            m = hand.doubled() ? handColor("doubled", Material.YELLOW_STAINED_GLASS_PANE)
                    : active ? handColor("active", Material.LIGHT_BLUE_STAINED_GLASS_PANE)
                    : handColor("waiting", Material.WHITE_STAINED_GLASS_PANE);
            state = up.size() < shown ? "face-down" : hand.doubled() ? "doubled" : active ? "active" : "waiting";
        }
        String stateText = g.string(MENU + ".hand-state." + state, switch (state) {
            case "blackjack" -> "&6&lBLACKJACK!";
            case "win" -> "&aWin";
            case "push" -> "&ePush";
            case "lose" -> "&cLose";
            case "bust" -> "&cBust";
            case "surrender" -> "&7Surrendered";
            case "active" -> "&b▶ Your move";
            case "doubled" -> "&6Doubled";
            case "face-down" -> "&eClick your cards to turn them over";
            default -> "";
        });
        // Only the cards lying face up count; "?" for the others.
        String total = shown == 0 ? "-" : up.isEmpty() ? "?" : totalText(up);
        if (!up.isEmpty() && up.size() < shown) total = g.string(MENU + ".total-face-down", "{total} &7+ ?").replace("{total}", total);
        String name = g.string(MENU + ".hand-name", "&fHand {hand} &7· &f{total}")
                .replace("{hand}", String.valueOf(h + 1)).replace("{total}", total);
        // The pane's stack is the hand's total.
        int amount = up.isEmpty() ? 1 : Hand.bestTotal(up);
        put(label, Icons.named(new ItemStack(m), name, List.of(stateText,
                "&7Bet: &f" + money(unit * hand.stakeUnits()) + (hand.doubled() ? " &6(doubled)" : "")), amount, "active".equals(state), 0));
        int from = Math.max(0, shown - CARDS_SHOWN);
        for (int i = from; i < shown; i++) {
            int slot = label + 1 + (i - from), card = i;
            if (faceDown[h].get(i)) {
                setButton(GuiButton.builder().customItem(Icons.cardToTurn(plugin)).slot(slot).onClick(e -> turnOver(h, card)).build());
            } else {
                put(slot, Icons.card(plugin, hand.cards().get(i)));
            }
        }
    }

    /** The cards of hand {@code h} that are on the table and face up. */
    private List<Card> faceUp(int h) {
        Hand hand = round.hands().get(h);
        int shown = Math.min(handShown[h], hand.cards().size());
        List<Card> out = new ArrayList<>(shown);
        for (int i = 0; i < shown; i++) if (!faceDown[h].get(i)) out.add(hand.cards().get(i));
        return out;
    }

    private Material handColor(String state, Material def) {
        return plugin.gui().material(MENU + ".hand-colors." + state, def);
    }

    /** "15", "soft 17". */
    private String totalText(List<Card> cards) {
        int t = Hand.bestTotal(cards);
        return Hand.isSoft(cards) && t < 21 ? plugin.gui().string(MENU + ".soft", "soft ") + t : String.valueOf(t);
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
        PlayerShoe shoe = plugin.shoe(viewer.getUniqueId());
        CasinoSettings.ShoeRules rules = plugin.settings().shoe();
        shoe.prepare(plugin.settings().blackjack().decks(), rules.cutCard(), rules.reshuffleOnRaise(), unit, plugin.rng());
        round = new BlackjackRound(plugin.settings().blackjack(), shoe.shoe());
        round.deal();
        played = 0;
        dealerShown = 0;
        handShown[0] = handShown[1] = 0;
        holeShown = false;
        dealerFaceDown = -1;
        turnAllOver();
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
        int suspense = suspenseIndex(events);
        boolean revealed = false;
        for (int i = played; i < events.size(); i++) {
            BlackjackRound.Event ev = events.get(i);
            int delay = i == played ? 4 : ev.hand() == BlackjackRound.DEALER && revealed ? DEALER_TICKS : DEAL_TICKS;
            if (ev.kind() == BlackjackRound.Event.Kind.REVEAL_HOLE) {
                revealed = true;
                t.await(this::allFaceUp); // the dealer plays once the player has turned their cards over
            }
            if (i == suspense) {
                suspense(t, ev, delay);
                continue;
            }
            t.then(delay, () -> {
                apply(ev);
                sound("card", ev.hand() == BlackjackRound.DEALER ? 0.9f : 1.2f);
                if (isWatching()) refresh();
            });
        }
        int last = events.size();
        // The next decision, or the result, once every card of the player is face up.
        t.pause(4).await(this::allFaceUp).onDone(() -> {
            // Skipped (menu closed): show every card at once, face up.
            while (played < last) apply(events.get(played));
            dealerFaceDown = -1;
            turnAllOver();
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

    /**
     * The event of the dealer's last card, when it decides the round: after the player's decisions (not the opening
     * deal), with at least one hand still in play. -1 when there is no suspense to build.
     */
    private int suspenseIndex(List<BlackjackRound.Event> events) {
        if (played == 0 || round.phase() != BlackjackRound.Phase.DONE || suspenseBeats() == 0) return -1;
        boolean inPlay = false;
        for (Hand h : round.hands()) if (!h.bust() && !h.surrendered()) inPlay = true;
        if (!inPlay) return -1;
        int index = -1;
        boolean dealerTurn = false;
        for (int i = played; i < events.size(); i++) {
            BlackjackRound.Event ev = events.get(i);
            if (ev.kind() == BlackjackRound.Event.Kind.REVEAL_HOLE) dealerTurn = true;
            if (dealerTurn && ev.hand() == BlackjackRound.DEALER) index = i;
        }
        return index;
    }

    private int suspenseBeats() {
        return Math.max(0, Math.min(10, plugin.gui().number(MENU + ".suspense-beats", 3)));
    }

    /**
     * The dealer's last card: a drawn card lands face down (the hole card already is), a few beats tick with a
     * rising pitch, then it turns over.
     */
    private void suspense(Timeline t, BlackjackRound.Event ev, int delay) {
        boolean drawn = ev.kind() == BlackjackRound.Event.Kind.DEAL;
        t.then(delay, () -> {
            if (drawn) {
                apply(ev);
                dealerFaceDown = dealerShown - 1;
                sound("card", 0.9f);
            }
            if (isWatching()) refresh();
        });
        int beats = suspenseBeats();
        for (int b = 0; b < beats; b++) {
            float pitch = 0.8f + 0.3f * b;
            t.then(BEAT_TICKS, () -> sound("suspense", pitch));
        }
        t.then(BEAT_TICKS, () -> {
            if (drawn) dealerFaceDown = -1;
            else apply(ev); // the hole card turns over
            sound("card", 0.7f);
            if (isWatching()) refresh();
        });
    }

    private void apply(BlackjackRound.Event ev) {
        switch (ev.kind()) {
            case DEAL, DEAL_HOLE -> {
                if (ev.hand() == BlackjackRound.DEALER) dealerShown++;
                else {
                    if (clickToReveal()) faceDown[ev.hand()].set(handShown[ev.hand()]);
                    handShown[ev.hand()]++;
                }
            }
            case REVEAL_HOLE -> holeShown = true;
            case SPLIT -> {
                // Both hands keep a card of the pair, already face up.
                handShown[0] = 1;
                handShown[1] = 1;
                turnAllOver();
            }
        }
        played++;
    }

    // ------------------------------------------------------------------ turning the cards over

    /** The player's cards land face down and wait for a click ({@code click-to-reveal} in gui.yml). */
    private boolean clickToReveal() {
        return plugin.gui().flag(MENU + ".click-to-reveal", true);
    }

    private boolean anyFaceDown() {
        return !faceDown[0].isEmpty() || !faceDown[1].isEmpty();
    }

    private boolean allFaceUp() {
        return !anyFaceDown();
    }

    /** The player clicked one of their face-down cards. The dealing animation goes on by itself once all are up. */
    private void turnOver(int h, int card) {
        if (!faceDown[h].get(card)) return;
        faceDown[h].clear(card);
        sound("card", 1.4f);
        refresh();
    }

    private void turnAllOver() {
        for (BitSet b : faceDown) b.clear();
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
            turnAllOver();
            settle(round.totalReturnUnits() * unit);
        }
        super.endNow();
    }
}
