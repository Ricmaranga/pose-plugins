package it.bamboo.casino.live;

import it.bamboo.casino.BambooCasino;
import it.bamboo.casino.Game;
import it.bamboo.casino.config.CasinoSettings;
import it.bamboo.casino.config.GameSettings;
import it.bamboo.casino.gui.GameMenu;
import it.bamboo.casino.money.Stake;
import it.bamboo.casino.session.Tickable;
import it.bamboo.core.BambooCore;
import it.bamboo.core.gui.BambooGui;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.logging.Level;

/**
 * A server-wide table: every player watches the same round and sees every bet. One per live game, main thread only.
 * <pre>
 *  IDLE ── first bet (live mode) or /casino live &lt;game&gt; start ──▶ BETTING (countdown, anyone can bet)
 *  BETTING ── countdown over ──▶ PLAYING (result drawn now, everyone watches the same animation) ──▶ RESULT ──▶ IDLE
 * </pre>
 * Every bet is a {@link Stake} taken by the bank, so it sits in the ledger until it is settled exactly once. Bets
 * placed during the countdown are refunded if the round is cancelled, if their player leaves before the round starts,
 * and on shutdown; a round that is playing when the plugin stops jumps to its end and pays ({@link #finish()}).
 * Views ({@link LiveView}) only draw; closing one changes nothing.
 */
public abstract class LiveTable implements Tickable {

    public enum Phase {IDLE, BETTING, PLAYING, RESULT}

    protected final BambooCasino plugin;
    protected final Game game;
    private final Map<UUID, LiveBet> bets = new LinkedHashMap<>();
    private Phase phase = Phase.IDLE;
    private int ticksLeft;
    private boolean event;

    protected LiveTable(BambooCasino plugin, Game game) {
        this.plugin = plugin;
        this.game = game;
    }

    // ------------------------------------------------------------------ state

    public Game game() {
        return game;
    }

    public Phase phase() {
        return phase;
    }

    /** The current round was started by an admin. */
    public boolean isEvent() {
        return event;
    }

    public CasinoSettings.Live live() {
        return plugin.settings().live(game);
    }

    public GameSettings betting() {
        return plugin.settings().game(game);
    }

    /** Players opening this game get the shared table: always in live mode, otherwise while a round runs. */
    public boolean isOpen() {
        return live().enabled() || phase != Phase.IDLE;
    }

    /** True while a bet can be placed (or added to): the countdown, or before the first bet in live mode. */
    public boolean takingBets() {
        return phase == Phase.BETTING || (phase == Phase.IDLE && live().enabled());
    }

    /** Seconds left in the countdown (betting) or before the next round can start (result). */
    public int secondsLeft() {
        return phase == Phase.BETTING || phase == Phase.RESULT ? (ticksLeft + 19) / 20 : 0;
    }

    /** Every bet of the round, biggest first. */
    public List<LiveBet> bets() {
        List<LiveBet> out = new ArrayList<>(bets.values());
        out.sort(Comparator.comparingDouble(LiveBet::amount).reversed());
        return out;
    }

    public LiveBet bet(UUID player) {
        return bets.get(player);
    }

    public double total() {
        double sum = 0;
        for (LiveBet b : bets.values()) sum += b.amount();
        return sum;
    }

    public String name() {
        return plugin.tableName(game.id());
    }

    // ------------------------------------------------------------------ actions

    /**
     * Bets {@code amount}, or adds it to the player's bet in this round. The first bet of a live-mode table starts the
     * countdown. Tells the player why when it can't.
     */
    public boolean placeBet(Player player, double amount) {
        GameSettings gs = betting();
        if (!gs.enabled()) {
            plugin.messages().send(player, "game.disabled", "game", name());
            return false;
        }
        if (!player.hasPermission(game.permission())) {
            plugin.messages().send(player, "command.no-permission");
            return false;
        }
        if (!takingBets()) {
            plugin.messages().send(player, "live.bets-closed");
            sound(player, "error");
            return false;
        }
        LiveBet existing = bets.get(player.getUniqueId());
        if (existing != null) {
            double add = plugin.bank().normalize(existing.stake().currency(), amount);
            if (existing.amount() + add > gs.maxBet() + 1e-9) {
                plugin.messages().send(player, "live.max-bet", "max", plugin.bank().format(existing.stake().currency(), gs.maxBet()));
                sound(player, "error");
                return false;
            }
            if (!plugin.bank().raise(player, existing.stake(), add)) {
                sound(player, "error");
                return false;
            }
        } else {
            Stake stake = plugin.bank().take(player, game, game.id(), gs, amount);
            if (stake == null) {
                sound(player, "error");
                return false;
            }
            LiveBet bet = new LiveBet(player, stake);
            bets.put(player.getUniqueId(), bet);
            onBetPlaced(bet);
        }
        plugin.rememberBet(player, game.id(), amount);
        LiveBet b = bets.get(player.getUniqueId());
        plugin.messages().send(player, "live.bet-placed", "game", name(), "total", plugin.bank().format(b.stake().currency(), b.amount()));
        sound(player, "chip");
        if (phase == Phase.IDLE) openBetting(live().bettingSeconds(), false);
        else redrawAll();
        return true;
    }

    /**
     * {@code /casino live <game> start}: opens a round for everyone now, announced to the whole server.
     *
     * @return false if a round is already running
     */
    public boolean startEvent(int seconds) {
        if (phase != Phase.IDLE) return false;
        openBetting(seconds, true);
        return true;
    }

    /**
     * {@code /casino live <game> cancel}: refunds every bet of a round that hasn't started.
     *
     * @return the number of bets refunded, or -1 if no round is taking bets
     */
    public int cancel() {
        if (phase != Phase.BETTING) return -1;
        int n = bets.size();
        for (LiveBet b : new ArrayList<>(bets.values())) refund(b, "live.cancelled");
        toIdle();
        return n;
    }

    /** A player left: a bet waiting for the round is refunded; during the round the game decides ({@link #leftDuringRound}). */
    public void quit(UUID player) {
        LiveBet b = bets.get(player);
        if (b == null || b.settled()) return;
        if (phase == Phase.BETTING) {
            plugin.bank().refund(b.stake());
            bets.remove(player);
            if (bets.isEmpty() && !event) toIdle();
            else redrawAll();
        } else if (phase == Phase.PLAYING) {
            leftDuringRound(b);
        }
    }

    private void openBetting(int seconds, boolean byAdmin) {
        phase = Phase.BETTING;
        ticksLeft = Math.max(1, seconds) * 20;
        event = byAdmin;
        plugin.animator().play(this);
        if (byAdmin) plugin.bank().broadcast("live.event", "game", name(), "id", game.id(), "seconds", seconds);
        else if (live().announce()) plugin.bank().broadcast("live.round-open", "game", name(), "id", game.id(), "seconds", seconds);
        redrawAll();
    }

    private void closeBets() {
        if (bets.isEmpty()) {
            for (Player p : viewers()) plugin.messages().send(p, "live.no-bets", "game", name());
            toIdle();
            return;
        }
        phase = Phase.PLAYING;
        beginRound();
        redrawAll();
    }

    private void endRound() {
        phase = Phase.RESULT;
        ticksLeft = live().resultSeconds() * 20;
        redrawAll();
    }

    private void toIdle() {
        bets.clear();
        event = false;
        phase = Phase.IDLE;
        ticksLeft = 0;
        redrawAll();
    }

    // ------------------------------------------------------------------ Tickable

    @Override
    public boolean tick() {
        switch (phase) {
            case BETTING -> {
                if (--ticksLeft <= 0) closeBets();
                else if (ticksLeft % 20 == 0) redrawAll(); // the countdown
            }
            case PLAYING -> {
                if (!playTick()) endRound();
            }
            case RESULT -> {
                if (--ticksLeft <= 0) toIdle();
                else if (ticksLeft % 20 == 0) redrawAll(); // "next round in ..."
            }
            case IDLE -> {
            }
        }
        return phase != Phase.IDLE;
    }

    /** Shutdown (or a failed animation): bets waiting for the round are refunded, a round being played pays now. */
    @Override
    public void finish() {
        if (phase == Phase.BETTING) {
            for (LiveBet b : new ArrayList<>(bets.values())) refund(b, null);
        } else if (phase == Phase.PLAYING) {
            finishRound();
        }
        bets.clear();
        event = false;
        phase = Phase.IDLE;
        plugin.animator().stop(this);
        redrawAll(); // after a failed animation; on shutdown the views are already closed
    }

    // ------------------------------------------------------------------ for the games

    /** A new bet was placed (crash: give it the player's auto cash-out). */
    protected void onBetPlaced(LiveBet bet) {
    }

    /** Bets are closed: draw the result and start the animation everyone watches. */
    protected abstract void beginRound();

    /** One tick of the round. @return false once every bet is settled and the result is on screen */
    protected abstract boolean playTick();

    /** Jumps to the end of the round now and settles every bet that isn't yet. */
    protected abstract void finishRound();

    /** A player left during the round. Default: nothing, their bet is settled with everyone else's. */
    protected void leftDuringRound(LiveBet bet) {
    }

    /** Pays one bet (stake included) and tells its player. Settling twice does nothing. */
    protected double settle(LiveBet b, double payout) {
        if (b.settled()) return 0;
        double paid = plugin.bank().settle(b.stake(), payout);
        b.paid(paid);
        Player p = Bukkit.getPlayer(b.player());
        GameMenu.tellResult(plugin, p, b.stake(), paid, name(), p != null && isWatching(p));
        return paid;
    }

    private void refund(LiveBet b, String messageKey) {
        plugin.bank().refund(b.stake());
        Player p = Bukkit.getPlayer(b.player());
        if (p != null && messageKey != null) {
            plugin.messages().send(p, messageKey, "game", name(), "amount", plugin.bank().format(b.stake().currency(), b.amount()));
        }
    }

    protected List<LiveBet> unsettled() {
        List<LiveBet> out = new ArrayList<>();
        for (LiveBet b : bets.values()) if (!b.settled()) out.add(b);
        return out;
    }

    // ------------------------------------------------------------------ views

    /** Open views of this table. */
    public List<LiveView> views() {
        List<LiveView> out = new ArrayList<>();
        BambooCore core = BambooCore.getOrNull();
        if (core == null) return out;
        for (LiveView v : core.guis().openOfType(LiveView.class)) if (v.table() == this) out.add(v);
        return out;
    }

    protected List<Player> viewers() {
        List<Player> out = new ArrayList<>();
        for (LiveView v : views()) if (v instanceof BambooGui<?> gui) out.add(gui.getViewer());
        return out;
    }

    public boolean isWatching(Player player) {
        BambooCore core = BambooCore.getOrNull();
        return core != null && core.guis().get(player) instanceof LiveView v && v.table() == this;
    }

    protected void redrawAll() {
        forEachView(LiveView::redraw);
    }

    protected void frameAll() {
        forEachView(LiveView::frame);
    }

    /** A drawing bug must never stop a round: it is logged and the other views go on. */
    private void forEachView(Consumer<LiveView> action) {
        for (LiveView v : views()) {
            try {
                action.accept(v);
            } catch (RuntimeException e) {
                plugin.getLogger().log(Level.WARNING, "Could not draw the live " + game.id() + " table", e);
            }
        }
    }

    protected void soundAll(String event, float pitch) {
        for (Player p : viewers()) plugin.settings().sound(event).play(p, pitch);
    }

    protected void sound(Player p, String event) {
        plugin.settings().sound(event).play(p);
    }
}
