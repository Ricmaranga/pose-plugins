package it.bamboo.casino.gui.game;

import it.bamboo.casino.BambooCasino;
import it.bamboo.casino.Game;
import it.bamboo.casino.config.CasinoSettings;
import it.bamboo.casino.config.GuiConfig;
import it.bamboo.casino.engine.baccarat.BaccaratRound;
import it.bamboo.casino.engine.baccarat.BaccaratRound.Side;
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
 * Clicking a side bets on it and deals. Cards land face down and flip; a third card is squeezed a little longer.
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
    private int placedP, placedB, flippedP, flippedB;
    private boolean finished;

    public BaccaratMenu(BambooCasino plugin, Player viewer) {
        super(plugin, viewer, Game.BACCARAT, Game.BACCARAT.id(), plugin.settings().game(Game.BACCARAT),
                title(plugin, MENU, "&8Baccarat"), 6);
    }

    @Override
    protected void build() {
        GuiConfig g = plugin.gui();
        CasinoSettings.Baccarat rules = plugin.settings().baccarat();
        fillEmpty(GuiButton.filler(0, filler(MENU, Material.BLACK_STAINED_GLASS_PANE)));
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
        int placed = p ? placedP : placedB, flipped = p ? flippedP : flippedB;
        int total = round == null ? 0 : BaccaratRound.total((p ? round.player() : round.banker()).subList(0, flipped));
        ItemTemplate def = p ? ItemTemplate.of(0, Material.BLUE_STAINED_GLASS_PANE, "&9&lPLAYER &7· &f{total}")
                : ItemTemplate.of(0, Material.RED_STAINED_GLASS_PANE, "&c&lBANKER &7· &f{total}");
        setButton(g.template(MENU + "." + side.name().toLowerCase(Locale.ROOT) + "-label", def).withSlot(p ? PLAYER_LABEL : BANKER_LABEL)
                .toBuilder("total", round == null || flipped == 0 ? "-" : total).build());
        if (round == null) return;
        int[] slots = p ? PLAYER_CARDS : BANKER_CARDS;
        var cards = p ? round.player() : round.banker();
        for (int i = 0; i < placed && i < slots.length; i++) {
            ItemStack item = i < flipped ? Icons.card(plugin, cards.get(i)) : Icons.cardBack(plugin);
            put(slots[i], item);
        }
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
        placedP = placedB = flippedP = flippedB = 0;
        finished = false;
        refresh();

        Timeline t = new Timeline();
        List<BaccaratRound.Deal> order = round.order();
        // Face down, in dealing order...
        for (int i = 0; i < Math.min(4, order.size()); i++) {
            Side to = order.get(i).to();
            t.then(6, () -> {
                if (to == Side.PLAYER) placedP++;
                else placedB++;
                sound("card", 0.9f);
                if (isWatching()) refresh();
            });
        }
        // ...then turned over two by two.
        t.then(10, () -> {
            flippedP = 2;
            sound("card", 1.3f);
            if (isWatching()) refresh();
        });
        t.then(10, () -> {
            flippedB = 2;
            sound("card", 1.3f);
            if (isWatching()) refresh();
        });
        // Third cards: dealt, then squeezed.
        for (int i = 4; i < order.size(); i++) {
            Side to = order.get(i).to();
            t.then(14, () -> {
                if (to == Side.PLAYER) placedP++;
                else placedB++;
                sound("card", 0.9f);
                if (isWatching()) refresh();
            });
            t.then(18, () -> {
                if (to == Side.PLAYER) flippedP++;
                else flippedB++;
                sound("card", 1.4f);
                if (isWatching()) refresh();
            });
        }
        t.pause(8).onDone(() -> {
            placedP = flippedP = round.player().size();
            placedB = flippedB = round.banker().size();
            finished = true;
            settle(payout);
            if (isWatching()) refresh();
        });
        animate(t);
    }
}
