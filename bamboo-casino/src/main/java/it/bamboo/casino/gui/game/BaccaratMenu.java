package it.bamboo.casino.gui.game;

import it.bamboo.casino.BambooCasino;
import it.bamboo.casino.Game;
import it.bamboo.casino.config.CasinoSettings;
import it.bamboo.casino.engine.baccarat.BaccaratRound;
import it.bamboo.casino.engine.baccarat.BaccaratRound.Side;
import it.bamboo.casino.engine.cards.Card;
import it.bamboo.casino.engine.cards.Shoe;
import it.bamboo.casino.gui.GameMenu;
import it.bamboo.casino.gui.Icons;
import it.bamboo.casino.session.Timeline;
import it.bamboo.core.gui.GuiButton;
import it.bamboo.core.gui.GuiConfig;
import it.bamboo.core.gui.ItemTemplate;
import it.bamboo.core.util.Numbers;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.Locale;

/**
 * Punto Banco.
 * <pre>
 *  row 0   help  ·  ·  · [status] ·  ·  · payouts
 *  row 1   ·  · PLAYER  ·  ·  · BANKER ·  ·
 *  row 2   ·  P  P  P   ·  B  B  B  ·
 *  row 3   ·  ▒  ▒  ▒  tie ▒  ▒  ▒  ·      lights up on the winning side
 *  row 4   ·  ·  bet PLAYER · bet TIE · bet BANKER ·  ·
 *  row 5   bet bar ........................ deal again
 * </pre>
 * Clicking a side bets on it and deals. Cards land face down and are turned over hand by hand, Player first. The hand
 * the player bet on (both hands for a tie) is theirs to turn: its cards glow and wait for their clicks
 * ({@code click-to-reveal}). The dealer turns the other hand, and squeezes a third card a little longer.
 */
public final class BaccaratMenu extends GameMenu {

    public static final String MENU = "baccarat-menu";
    private static final int STATUS = 4;
    private static final int PLAYER_LABEL = 11, BANKER_LABEL = 15;
    private static final int[] PLAYER_CARDS = {19, 20, 21}, BANKER_CARDS = {23, 24, 25};
    private static final int[] PLAYER_LIGHTS = {28, 29, 30}, BANKER_LIGHTS = {32, 33, 34};
    private static final int TIE_LIGHT = 31;
    private static final int BET_PLAYER = 38, BET_TIE = 40, BET_BANKER = 42;

    private BaccaratRound round;
    private Side chosen;
    /** Cards on the table, per hand ({@link #at}). */
    private final int[] placed = new int[2];
    /** Cards lying face up, per hand (bit = card index). */
    private final BitSet[] up = {new BitSet(), new BitSet()};
    /** The hand whose face-down cards the player turns over now, or null. */
    private Side turning;
    private boolean finished;

    public BaccaratMenu(BambooCasino plugin, Player viewer) {
        super(plugin, viewer, Game.BACCARAT, Game.BACCARAT.id(), plugin.settings().game(Game.BACCARAT),
                title(plugin, MENU, "&8Baccarat"), 6);
    }

    @Override
    protected void build() {
        GuiConfig g = plugin.gui();
        CasinoSettings.Baccarat rules = plugin.settings().baccarat();
        fillEmpty(filler(MENU, Material.BLACK_STAINED_GLASS_PANE));
        Material felt = g.material(MENU + ".felt", Material.GREEN_STAINED_GLASS_PANE);
        for (int i = 9; i < 45; i++) put(i, Icons.pane(felt));

        Object[] ph = with(betPlaceholders(), "banker_pays", Numbers.format(rules.bankerPays()) + ":1",
                "tie_pays", Numbers.format(rules.tiePays()) + ":1");
        setButton(g.template(MENU + ".help", ItemTemplate.of(0, Material.BOOK, "&eHow to play",
                "&7Bet on the hand that will be", "&7closest to &f9&7: Player or Banker,", "&7or on a Tie.", "",
                "&7Tens and faces count 0, the total", "&7is the last digit (7 + 8 = 5).", "&7The cards follow the fixed rules:",
                "&7you only choose where to bet.")).toBuilder(ph).build());
        setButton(g.template(MENU + ".payouts", ItemTemplate.of(8, Material.PAPER, "&ePayouts", "&9Player &71:1",
                "&cBanker &7{banker_pays}", "&aTie &7{tie_pays}", "{tie_rule}")).toBuilder(with(ph, "tie_rule",
                rules.tiePushes() ? g.string(MENU + ".tie-pushes", "&8On a tie, Player and Banker bets are returned.") : "")).build());

        drawStatus();
        drawSide(Side.PLAYER);
        drawSide(Side.BANKER);
        drawLights();

        setButton(sideButton(Side.PLAYER, BET_PLAYER, ItemTemplate.of(0, Material.BLUE_CONCRETE, "&9&lBet on PLAYER", "&7Pays &f1:1", "", "&eClick to bet &f{bet}&e and deal")));
        setButton(sideButton(Side.TIE, BET_TIE, ItemTemplate.of(0, Material.LIME_CONCRETE, "&a&lBet on TIE", "&7Pays &f{tie_pays}", "", "&eClick to bet &f{bet}&e and deal")));
        setButton(sideButton(Side.BANKER, BET_BANKER, ItemTemplate.of(0, Material.RED_CONCRETE, "&c&lBet on BANKER", "&7Pays &f{banker_pays}", "", "&eClick to bet &f{bet}&e and deal")));

        drawBetBar(BOTTOM_BAR);
        ItemTemplate again = ItemTemplate.of(0, Material.LIME_CONCRETE, "&a&lDeal again", "&7Same bet: &e{bet} &7on {side}");
        if (roundRunning()) playButton(MENU, BOTTOM_BAR.play(), again, () -> {
        });
        else if (chosen != null) {
            Side side = chosen;
            setButton(g.template(MENU + ".play", again).withSlot(BOTTOM_BAR.play()).toBuilder(with(ph, "side", sideName(side)))
                    .onClick(e -> play(side)).build());
        }
    }

    private GuiButton sideButton(Side side, int slot, ItemTemplate def) {
        GuiConfig g = plugin.gui();
        Object[] ph = with(betPlaceholders(), "banker_pays", Numbers.format(plugin.settings().baccarat().bankerPays()) + ":1",
                "tie_pays", Numbers.format(plugin.settings().baccarat().tiePays()) + ":1");
        GuiButton.Builder b = g.template(MENU + ".bet-" + side.name().toLowerCase(Locale.ROOT), def).withSlot(slot).toBuilder(ph)
                .glow(side == chosen && roundRunning());
        if (!roundRunning()) b.onClick(e -> play(side));
        return b.build();
    }

    private String sideName(Side side) {
        return plugin.gui().string(MENU + ".side." + side.name().toLowerCase(Locale.ROOT), switch (side) {
            case PLAYER -> "&9Player";
            case BANKER -> "&cBanker";
            case TIE -> "&aTie";
        });
    }

    // ------------------------------------------------------------------ drawing

    private void drawStatus() {
        GuiConfig g = plugin.gui();
        if (round == null) {
            setButton(g.template(MENU + ".status-idle", ItemTemplate.of(STATUS, Material.CLOCK, "&ePlace your bet",
                    "&7Choose an amount, then click", "&9Player&7, &aTie &7or &cBanker&7.")).toBuilder().build());
        } else if (!finished && turning != null) {
            setButton(g.template(MENU + ".status-turn", ItemTemplate.of(STATUS, Material.ENDER_EYE, "&e&lTurn the cards over",
                            "&7Click the {hand} &7cards", "&7to see them.", "", "&7Your bet: {side}"))
                    .toBuilder("hand", sideName(turning), "side", sideName(chosen)).glow(true).build());
        } else if (!finished) {
            setButton(g.template(MENU + ".status-dealing", ItemTemplate.of(STATUS, Material.CLOCK, "&eDealing...", "&7Your bet: {side}"))
                    .toBuilder("side", sideName(chosen)).build());
        } else {
            Side w = round.winner();
            setButton(g.template(MENU + ".status-result", ItemTemplate.of(STATUS, Material.EMERALD, "{winner} &f&lwins",
                            "&9Player &f{player} &7- &c{banker} &cBanker", round.natural() ? "&8Natural" : "", "", "&7Your bet: {side}"))
                    .toBuilder("winner", w == Side.TIE ? plugin.gui().string(MENU + ".tie-name", "&a&lTie,") : sideName(w),
                            "player", round.playerTotal(), "banker", round.bankerTotal(), "side", sideName(chosen))
                    .glow(true).build());
        }
    }

    private void drawSide(Side side) {
        GuiConfig g = plugin.gui();
        boolean p = side == Side.PLAYER;
        List<Card> cards = round == null ? List.of() : p ? round.player() : round.banker();
        int placed = Math.min(this.placed[at(side)], cards.size());
        BitSet faceUp = up[at(side)];
        // The total counts the cards lying face up.
        List<Card> seen = new ArrayList<>();
        for (int i = 0; i < placed; i++) if (faceUp.get(i)) seen.add(cards.get(i));
        ItemTemplate def = p ? ItemTemplate.of(0, Material.BLUE_STAINED_GLASS_PANE, "&9&lPLAYER &7· &f{total}")
                : ItemTemplate.of(0, Material.RED_STAINED_GLASS_PANE, "&c&lBANKER &7· &f{total}");
        setButton(g.template(MENU + "." + side.name().toLowerCase(Locale.ROOT) + "-label", def).withSlot(p ? PLAYER_LABEL : BANKER_LABEL)
                .toBuilder("total", seen.isEmpty() ? "-" : BaccaratRound.total(seen)).build());
        if (round == null) return;
        int[] slots = p ? PLAYER_CARDS : BANKER_CARDS;
        for (int i = 0; i < placed && i < slots.length; i++) {
            int card = i;
            if (faceUp.get(i)) put(slots[i], Icons.card(plugin, cards.get(i)));
            else if (turning == side) {
                setButton(GuiButton.builder().customItem(Icons.cardToTurn(plugin)).slot(slots[i]).onClick(e -> turnOver(side, card)).build());
            } else put(slots[i], Icons.cardBack(plugin));
        }
    }

    /** Index of a hand in {@link #placed} and {@link #up}. */
    private static int at(Side hand) {
        return hand == Side.PLAYER ? 0 : 1;
    }

    private void drawLights() {
        if (round == null || !finished) return;
        Side w = round.winner();
        Material on = Material.LIME_STAINED_GLASS_PANE;
        if (w == Side.PLAYER) for (int s : PLAYER_LIGHTS) put(s, Icons.pane(on));
        if (w == Side.BANKER) for (int s : BANKER_LIGHTS) put(s, Icons.pane(on));
        if (w == Side.TIE) put(TIE_LIGHT, Icons.pane(on));
    }

    // ------------------------------------------------------------------ the coup

    private void play(Side side) {
        if (roundRunning()) return;
        if (!settings.enabled()) {
            plugin.messages().send(viewer, "game.disabled", "game", tableName());
            return;
        }
        if (startRound(bet) == null) {
            refresh();
            return;
        }
        CasinoSettings.Baccarat rules = plugin.settings().baccarat();
        double wager = stake.amount();
        chosen = side;
        round = BaccaratRound.play(Shoe.shuffled(rules.decks(), plugin.rng()));
        double payout = wager * round.returnFor(side, rules.bankerPays(), rules.tiePays(), rules.tiePushes());
        placed[0] = placed[1] = 0;
        up[0].clear();
        up[1].clear();
        turning = null;
        finished = false;
        refresh();

        Timeline t = new Timeline();
        List<BaccaratRound.Deal> order = round.order();
        // Face down, in dealing order...
        for (int i = 0; i < Math.min(4, order.size()); i++) place(t, order.get(i).to(), 6);
        // ...then turned over hand by hand, the Player first.
        reveal(t, Side.PLAYER, 10, 1.3f);
        reveal(t, Side.BANKER, 10, 1.3f);
        // Third cards: dealt, then squeezed.
        for (int i = 4; i < order.size(); i++) {
            Side to = order.get(i).to();
            place(t, to, 14);
            reveal(t, to, 18, 1.4f);
        }
        t.pause(8).onDone(() -> {
            // Skipped (menu closed): every card on the table, face up.
            placed[0] = round.player().size();
            placed[1] = round.banker().size();
            up[0].set(0, placed[0]);
            up[1].set(0, placed[1]);
            turning = null;
            finished = true;
            settle(payout);
            if (isWatching()) refresh();
        });
        animate(t);
    }

    /** A card of {@code hand} lands face down. */
    private void place(Timeline t, Side hand, int delay) {
        t.then(delay, () -> {
            placed[at(hand)]++;
            sound("card", 0.9f);
            if (isWatching()) refresh();
        });
    }

    /**
     * Turns over the face-down cards of {@code hand}: the dealer after {@code delay}, or the player by clicking them
     * when it is their hand, and the round waits for them.
     */
    private void reveal(Timeline t, Side hand, int delay, float pitch) {
        if (yours(hand)) {
            t.then(0, () -> {
                turning = hand;
                if (isWatching()) refresh();
            });
            t.await(() -> up[at(hand)].nextClearBit(0) >= placed[at(hand)]);
            t.then(0, () -> {
                turning = null;
                if (isWatching()) refresh();
            });
            return;
        }
        t.then(delay, () -> {
            up[at(hand)].set(0, placed[at(hand)]);
            sound("card", pitch);
            if (isWatching()) refresh();
        });
    }

    /** The player turns the cards of the hand they bet on, both hands for a tie ({@code click-to-reveal} in gui.yml). */
    private boolean yours(Side hand) {
        return plugin.gui().flag(MENU + ".click-to-reveal", true) && (chosen == hand || chosen == Side.TIE);
    }

    /** The player clicked a face-down card of the hand they are turning over. */
    private void turnOver(Side hand, int card) {
        if (turning != hand || up[at(hand)].get(card)) return;
        up[at(hand)].set(card);
        sound("card", 1.3f);
        refresh();
    }
}
