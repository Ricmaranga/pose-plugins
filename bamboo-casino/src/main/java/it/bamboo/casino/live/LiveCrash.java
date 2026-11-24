package it.bamboo.casino.live;

import it.bamboo.casino.BambooCasino;
import it.bamboo.casino.Game;
import it.bamboo.casino.config.CasinoSettings;
import it.bamboo.casino.engine.crash.CrashMath;
import it.bamboo.casino.gui.game.CrashArt;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * The server-wide crash: one rocket for everybody, each player cashes out on their own (button, auto cash-out, or the
 * max multiplier). The crash point is drawn at take-off; whoever is still in when it explodes loses. The rocket goes on
 * after everyone has cashed out, so all can see where it would have exploded.
 */
public final class LiveCrash extends LiveTable {

    /** Columns of sky in the live view (the last two show the players). */
    public static final int SKY_COLS = 7;
    private static final int MAX_HISTORY = 10;

    private final CrashArt.Stars stars = new CrashArt.Stars(SKY_COLS, ThreadLocalRandom.current());
    private final Map<UUID, Double> autoTargets = new HashMap<>();
    private final Deque<Double> history = new ArrayDeque<>();
    private CasinoSettings.Crash rules;
    private double crash;
    private long ticks;
    private double multiplier = 1;
    private boolean exploded;
    private int frame;

    public LiveCrash(BambooCasino plugin) {
        super(plugin, Game.CRASH);
    }

    // ------------------------------------------------------------------ what views draw

    /** The multiplier now (during the round) or where the last round ended. */
    public double multiplier() {
        return multiplier;
    }

    /** The last round ended in an explosion (not at the max multiplier). Only meaningful after a round. */
    public boolean exploded() {
        return exploded;
    }

    public CrashArt.Stars stars() {
        return stars;
    }

    /** Animation frame counter (the flame flickers on it). */
    public int frame() {
        return frame;
    }

    /** Where the last rounds crashed, newest first. */
    public List<Double> history() {
        return new ArrayList<>(history);
    }

    /** The player's auto cash-out (kept between rounds until they leave), 0 = off. */
    public double autoTarget(UUID player) {
        return autoTargets.getOrDefault(player, 0.0);
    }

    // ------------------------------------------------------------------ player actions

    /** Sets the auto cash-out; also for the bet already placed, as long as the rocket hasn't left. */
    public void setAuto(Player player, double target) {
        if (target <= 0) autoTargets.remove(player.getUniqueId());
        else autoTargets.put(player.getUniqueId(), target);
        LiveBet b = bet(player.getUniqueId());
        if (b != null && phase() != Phase.PLAYING) b.autoCashOut(Math.max(0, target));
        redrawAll();
    }

    /** CASH OUT: takes the current multiplier. @return false if the player has nothing in the air */
    public boolean cashOut(Player player) {
        if (phase() != Phase.PLAYING || crash <= 1.0) return false;
        LiveBet b = bet(player.getUniqueId());
        if (b == null || b.settled()) return false;
        cashOut(b, multiplier);
        redrawAll();
        return true;
    }

    @Override
    protected void onBetPlaced(LiveBet bet) {
        bet.autoCashOut(autoTarget(bet.player()));
    }

    // ------------------------------------------------------------------ the round

    @Override
    protected void beginRound() {
        rules = plugin.settings().crash();
        crash = CrashMath.crashPoint(rules.houseEdge(), rules.maxMultiplier(), plugin.rng());
        ticks = 0;
        multiplier = 1;
        exploded = false;
        soundAll("start", 1f);
    }

    @Override
    protected boolean playTick() {
        ticks++;
        if (crash <= 1.0) { // the instant crash: nobody can cash out
            explode();
            return false;
        }
        double m = CrashMath.multiplierAt(ticks, rules.speed(), rules.acceleration());
        boolean changed = false;
        for (LiveBet b : unsettled()) {
            double auto = b.autoCashOut();
            if (auto > 0 && m >= auto && auto <= crash) {
                cashOut(b, auto);
                changed = true;
            }
        }
        if (crash >= rules.maxMultiplier() && m >= rules.maxMultiplier()) {
            multiplier = rules.maxMultiplier();
            for (LiveBet b : unsettled()) cashOut(b, multiplier);
            history(multiplier);
            return false;
        }
        if (m > crash) {
            multiplier = crash;
            explode();
            return false;
        }
        multiplier = m;
        if (ticks % CrashArt.scrollEvery(m) == 0) {
            stars.scroll(ThreadLocalRandom.current());
            frame++;
        }
        if (changed) redrawAll();
        else if (ticks % 2 == 0) frameAll();
        if (ticks % 10 == 0) soundAll("tick", (float) Math.min(2, 0.8 + Math.log(m)));
        return true;
    }

    private void cashOut(LiveBet b, double at) {
        if (b.settled()) return;
        b.cashedAt(at);
        settle(b, b.amount() * at);
        Player p = Bukkit.getPlayer(b.player());
        if (p != null && isWatching(p)) sound(p, "cashout");
    }

    private void explode() {
        exploded = true;
        for (LiveBet b : unsettled()) settle(b, 0);
        history(crash);
        soundAll("crash", 1f);
    }

    private void history(double at) {
        history.addFirst(at);
        while (history.size() > MAX_HISTORY) history.removeLast();
    }

    /** Shutdown mid-flight: everyone still in cashes out now (an instant crash stays lost, as it would anyway). */
    @Override
    protected void finishRound() {
        if (crash <= 1.0) {
            explode();
            return;
        }
        for (LiveBet b : unsettled()) cashOut(b, multiplier);
        history(multiplier);
    }

    /** Leaving mid-flight cashes out at the current multiplier, like closing the solo crash. */
    @Override
    protected void leftDuringRound(LiveBet bet) {
        if (crash > 1.0) cashOut(bet, multiplier);
    }

    /** A player left the server: forget their auto cash-out too. */
    @Override
    public void quit(UUID player) {
        super.quit(player);
        autoTargets.remove(player);
    }
}
