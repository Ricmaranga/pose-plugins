package it.bamboo.casino.gui.game;

import it.bamboo.casino.BambooCasino;
import it.bamboo.casino.Game;
import it.bamboo.casino.gui.GameMenu;
import it.bamboo.casino.gui.Icons;
import it.bamboo.casino.live.LiveBet;
import it.bamboo.casino.live.LiveCrash;
import it.bamboo.casino.live.LiveTable;
import it.bamboo.casino.live.LiveView;
import it.bamboo.core.gui.GuiButton;
import it.bamboo.core.gui.GuiConfig;
import it.bamboo.core.gui.ItemTemplate;
import it.bamboo.core.util.Numbers;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * One player's view of the server-wide crash: the same rocket, sky and multiplier for everybody, and on the right the
 * players with their bets and when they cashed out. Bet during the countdown, cash out during the flight. Closing it
 * changes nothing (auto cash-out still works; logging out cashes out at the current multiplier).
 * <pre>
 *  sky sky sky [x] sky sky sky | P P
 *  sky ...                     | P P
 *  sky ...                     | P P
 *  sky ... [rocket]            | P P
 *  sky ... [flame]             | P P
 *  back chips chips chips [bet] chips chips auto PLACE BET / CASH OUT
 * </pre>
 */
public final class LiveCrashMenu extends GameMenu implements LiveView {

    public static final String MENU = "live-crash";
    private static final int DISPLAY = 3, ROCKET = 30, FLAME = 39, BACK = 45, AUTO = 52;
    private static final int[] PLAYERS = {7, 8, 16, 17, 25, 26, 34, 35, 43, 44};
    private static final BarSlots BAR = new BarSlots(-1, BOTTOM_BAR.chips(), BOTTOM_BAR.display(), BOTTOM_BAR.play());

    private final LiveCrash table;

    public LiveCrashMenu(BambooCasino plugin, Player viewer) {
        super(plugin, viewer, Game.CRASH, Game.CRASH.id(), plugin.settings().game(Game.CRASH), title(plugin, MENU, "&8Live Crash"), 6);
        this.table = plugin.live().crash();
    }

    @Override
    protected void build() {
        fillEmpty(filler(CrashArt.MENU, Material.BLACK_STAINED_GLASS_PANE));
        drawSky();
        drawRocket();
        drawDisplay();
        drawPlayers();
        setButton(Icons.lobbyBack(plugin.gui()).withSlot(BACK).toBuilder(betPlaceholders()).onClick(e -> back()).build());
        drawBetBar(BAR);
        drawAuto();
        drawPlay();
    }

    private boolean flying() {
        return table.phase() == LiveTable.Phase.PLAYING;
    }

    private boolean crashed() {
        return table.phase() == LiveTable.Phase.RESULT && table.exploded();
    }

    private double shownMultiplier() {
        return flying() || table.phase() == LiveTable.Phase.RESULT ? table.multiplier() : 1;
    }

    // ------------------------------------------------------------------ drawing

    private void drawSky() {
        CrashArt.paintSky(plugin.gui(), table.stars(), shownMultiplier(), crashed(),
                slot -> slot == DISPLAY || slot == ROCKET || slot == FLAME, this::put);
    }

    private void drawRocket() {
        GuiConfig g = plugin.gui();
        String m = times(shownMultiplier());
        if (crashed()) {
            put(ROCKET, CrashArt.explosion(g, m));
            put(FLAME, CrashArt.flame(false));
            return;
        }
        put(ROCKET, CrashArt.rocket(g, m));
        put(FLAME, flying() ? CrashArt.flame(table.frame() % 2 == 0) : Icons.pane(CrashArt.sky(g, shownMultiplier(), false)));
    }

    private void drawDisplay() {
        GuiConfig g = plugin.gui();
        double m = shownMultiplier();
        LiveBet mine = table.bet(viewer.getUniqueId());
        Object[] ph = with(betPlaceholders(), "multiplier", times(m), "seconds", table.secondsLeft(),
                "players", table.bets().size(), "total", money(table.total()),
                "cashout", mine == null || mine.settled() ? "-" : money(mine.amount() * m));
        ItemTemplate t;
        int amount = 1;
        switch (table.phase()) {
            case PLAYING -> {
                t = g.template(MENU + ".display-flying", ItemTemplate.of(DISPLAY, Material.GOLD_INGOT, "&a&l{multiplier}",
                        "&7Your cash out now: &f{cashout}"));
                amount = (int) Math.max(1, Math.min(64, Math.floor(m)));
            }
            case BETTING -> {
                t = g.template(MENU + ".display-betting", ItemTemplate.of(DISPLAY, Material.CLOCK, "&eLaunch in &f{seconds}s",
                        "&7Players: &f{players}", "&7Bets: &f{total}"));
                amount = Math.max(1, Math.min(64, table.secondsLeft()));
            }
            case RESULT -> t = table.exploded()
                    ? g.template(MENU + ".display-crashed", ItemTemplate.of(DISPLAY, Material.GOLD_INGOT, "&c&lCrashed at {multiplier}",
                    "&7Next round in &f{seconds}s"))
                    : g.template(MENU + ".display-max", ItemTemplate.of(DISPLAY, Material.GOLD_INGOT, "&a&lMax reached: {multiplier}",
                    "&7Next round in &f{seconds}s"));
            default -> t = table.isOpen()
                    ? g.template(MENU + ".display-idle", ItemTemplate.of(DISPLAY, Material.GOLD_INGOT, "&e&lLive Crash",
                    "&7Everyone rides the same rocket.", "&7Place a bet to start a round:", "&7others get a countdown to join."))
                    : g.template(MENU + ".display-over", ItemTemplate.of(DISPLAY, Material.GOLD_INGOT, "&e&lThe live round is over",
                    "&7Play on your own, or wait", "&7for the next live round."));
        }
        List<String> last = new ArrayList<>();
        for (double c : table.history()) last.add((c >= 2 ? "&a" : "&c") + times(c));
        GuiButton.Builder b = t.withSlot(DISPLAY).toBuilder(ph).amount(amount).glow(flying());
        if (!last.isEmpty()) {
            b.addLore("");
            b.addLore(g.string(MENU + ".last", "&7Last rounds: {list}").replace("{list}", String.join("&8, ", last.subList(0, Math.min(6, last.size())))));
        }
        setButton(b.build());
    }

    /** Players by bet, biggest first; the last place says how many more there are. */
    private void drawPlayers() {
        GuiConfig g = plugin.gui();
        List<LiveBet> bets = table.bets();
        int shown = bets.size() > PLAYERS.length ? PLAYERS.length - 1 : bets.size();
        for (int i = 0; i < shown; i++) put(PLAYERS[i], head(bets.get(i)));
        for (int i = shown; i < PLAYERS.length; i++) put(PLAYERS[i], Icons.pane(g.material(MENU + ".panel", Material.GRAY_STAINED_GLASS_PANE)));
        if (bets.size() > shown) {
            List<String> lore = new ArrayList<>();
            for (int i = shown; i < bets.size() && lore.size() < 15; i++) lore.add("&7" + bets.get(i).name() + ": " + state(bets.get(i)));
            put(PLAYERS[PLAYERS.length - 1], Icons.named(new ItemStack(Material.PAPER),
                    g.string(MENU + ".more", "&7+{count} more").replace("{count}", String.valueOf(bets.size() - shown)), lore));
        }
    }

    private ItemStack head(LiveBet b) {
        List<String> lore = new ArrayList<>();
        lore.add(plugin.gui().string(MENU + ".head-bet", "&7Bet: &f{amount}").replace("{amount}", money(b.amount())));
        lore.add(state(b));
        boolean me = b.player().equals(viewer.getUniqueId());
        return Icons.named(b.head(), (me ? "&a" : "&e") + b.name(), lore, 1, b.cashedAt() > 0, 0);
    }

    /** "In the air", "Cashed out at 2.4x: $240", "Crashed"... */
    private String state(LiveBet b) {
        GuiConfig g = plugin.gui();
        if (b.cashedAt() > 0) {
            return g.string(MENU + ".head-cashed", "&aCashed out at {multiplier}: {amount}")
                    .replace("{multiplier}", times(b.cashedAt())).replace("{amount}", money(Math.max(0, b.paid())));
        }
        if (b.settled()) return g.string(MENU + ".head-crashed", "&cCrashed");
        if (flying()) return g.string(MENU + ".head-flying", "&eIn the air...");
        return b.autoCashOut() > 0 ? g.string(MENU + ".head-auto", "&7Auto cash out: &f{auto}").replace("{auto}", times(b.autoCashOut()))
                : g.string(MENU + ".head-waiting", "&7Waiting for take-off");
    }

    private void drawAuto() {
        GuiConfig g = plugin.gui();
        double auto = table.autoTarget(viewer.getUniqueId());
        setButton(g.template(CrashArt.MENU + ".auto", ItemTemplate.of(AUTO, Material.REPEATER, "&bAuto cash out: &f{auto}",
                        "&7Cash out by itself at this", "&7multiplier.", "", "&eClick: set &7· &eRight-click: off"))
                .withSlot(AUTO).toBuilder("auto", auto <= 0 ? g.string(CrashArt.MENU + ".auto-off", "off") : times(auto)).glow(auto > 0)
                .onLeft(e -> promptAuto())
                .onRight(e -> table.setAuto(viewer, 0)).build());
    }

    private void drawPlay() {
        GuiConfig g = plugin.gui();
        int slot = BAR.play();
        LiveBet mine = table.bet(viewer.getUniqueId());
        if (flying()) {
            if (mine != null && !mine.settled()) {
                setButton(g.template(MENU + ".cashout", ItemTemplate.of(slot, Material.EMERALD_BLOCK, "&a&lCASH OUT", "&7Take &f{cashout} &7now."))
                        .withSlot(slot).toBuilder("cashout", money(mine.amount() * table.multiplier())).glow(true)
                        .onClick(e -> table.cashOut(viewer)).build());
            } else {
                setButton(g.template(MENU + ".flying", ItemTemplate.of(slot, Material.CLOCK, "&7In the air...", "&8Bet on the next round."))
                        .withSlot(slot).toBuilder().build());
            }
        } else if (table.takingBets()) {
            ItemTemplate t = mine == null
                    ? g.template(MENU + ".place", ItemTemplate.of(slot, Material.LIME_CONCRETE, "&a&lPLACE BET", "&7Bet: &e{bet}"))
                    : g.template(MENU + ".add", ItemTemplate.of(slot, Material.LIME_CONCRETE, "&a&lADD &e{bet}", "&7You have &f{mine} &7on this round."));
            setButton(t.withSlot(slot).toBuilder(with(betPlaceholders(), "mine", mine == null ? "-" : money(mine.amount())))
                    .onClick(e -> {
                        table.placeBet(viewer, bet);
                        refresh();
                    }).build());
        } else if (table.isOpen()) {
            setButton(g.template(MENU + ".next", ItemTemplate.of(slot, Material.CLOCK, "&7Next round soon", "&8Bets open again in a moment."))
                    .withSlot(slot).toBuilder().build());
        } else {
            setButton(g.template(MENU + ".play-solo", ItemTemplate.of(slot, Material.LIME_CONCRETE, "&a&lPLAY ON YOUR OWN",
                    "&7The normal crash game.")).withSlot(slot).toBuilder().onClick(e -> navigate(() -> new CrashMenu(plugin, viewer))).build());
        }
    }

    private void promptAuto() {
        ask("crash.enter-auto", text -> {
            Double v = Numbers.parseDouble(text.replace("x", "").replace("X", ""));
            if (v == null || v < 1.01) plugin.messages().send(viewer, "crash.invalid-auto", "input", text);
            else table.setAuto(viewer, Math.floor(Math.min(v, plugin.settings().crash().maxMultiplier()) * 100) / 100);
            open();
        }, this::open);
    }

    @Override
    protected boolean betLocked() {
        return !table.takingBets();
    }

    // ------------------------------------------------------------------ LiveView

    @Override
    public LiveTable table() {
        return table;
    }

    @Override
    public void redraw() {
        refresh();
    }

    /** One frame of the flight: sky, rocket, multiplier and the cash-out amount. */
    @Override
    public void frame() {
        drawSky();
        drawRocket();
        drawDisplay();
        drawPlay();
    }
}
