package it.bamboo.casino.live;

import it.bamboo.casino.BambooCasino;
import it.bamboo.casino.Game;
import it.bamboo.casino.engine.wheel.WheelLayout;
import it.bamboo.casino.session.Timeline;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * The server-wide wheel of fortune: same rules as the solo wheel (every bet wins bet x the cell the light stops on),
 * one spin for everybody. The cell is drawn when bets close.
 */
public final class LiveWheel extends LiveTable {

    private static final int MAX_HISTORY = 10;

    private final Deque<WheelLayout.Segment> history = new ArrayDeque<>();
    /** The layout of the round being played (a reload mid-spin doesn't change it). */
    private WheelLayout wheel;
    private int light;
    private boolean lightOn;
    private int target;
    private Timeline spin;
    private WheelLayout.Segment result;

    public LiveWheel(BambooCasino plugin) {
        super(plugin, Game.WHEEL);
        this.light = plugin.rng().nextInt(plugin.settings().wheel().size());
    }

    // ------------------------------------------------------------------ what views draw

    /** The wheel to draw: the round's own during a round, the configured one otherwise. */
    public WheelLayout layout() {
        return wheel != null && (phase() == Phase.PLAYING || phase() == Phase.RESULT) ? wheel : plugin.settings().wheel();
    }

    /** Cell under the light, or -1 when the light is off. */
    public int light() {
        return lightOn ? light : -1;
    }

    /** The cell the last round stopped on (shown during the result), or null. */
    public WheelLayout.Segment result() {
        return phase() == Phase.RESULT ? result : null;
    }

    /** Last results, newest first. */
    public List<WheelLayout.Segment> history() {
        return new ArrayList<>(history);
    }

    // ------------------------------------------------------------------ the round

    @Override
    protected void beginRound() {
        wheel = plugin.settings().wheel();
        light = Math.floorMod(light, wheel.size());
        target = wheel.spin(plugin.rng());
        lightOn = true;
        int n = wheel.size();
        int[] delays = wheel.spinDelays(light, target);
        Timeline t = new Timeline();
        for (int i = 0; i < delays.length; i++) {
            float pitch = 2f - (float) ((i + 1) / (double) delays.length);
            t.then(delays[i], () -> {
                light = (light + 1) % n;
                frameAll();
                soundAll("tick", pitch);
            });
        }
        for (int blink = 0; blink < 3; blink++) {
            t.then(4, () -> {
                lightOn = false;
                frameAll();
            }).then(4, () -> {
                lightOn = true;
                frameAll();
            });
        }
        t.onDone(this::settleAll);
        spin = t;
    }

    @Override
    protected boolean playTick() {
        return spin != null && spin.tick();
    }

    @Override
    protected void finishRound() {
        if (spin != null) spin.finish();
        else settleAll();
    }

    private void settleAll() {
        light = target;
        lightOn = true;
        result = wheel.cell(target);
        history.addFirst(result);
        while (history.size() > MAX_HISTORY) history.removeLast();
        for (LiveBet b : unsettled()) settle(b, b.amount() * result.multiplier());
        spin = null;
    }
}
