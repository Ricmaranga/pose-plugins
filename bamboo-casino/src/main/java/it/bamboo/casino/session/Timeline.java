package it.bamboo.casino.session;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.function.BooleanSupplier;

/**
 * A scripted animation: frames that each wait a number of ticks, then a final step. Games decide the outcome before
 * building the timeline, so frames only draw; {@link #finish()} skips them and runs the final step (which renders the
 * result and pays), and the final step runs exactly once either way.
 * <p>
 * {@link #await} holds the timeline until the player does something (turns their cards over). {@link #finish()}
 * never waits, so the final step must not rely on the player having done it.
 */
public final class Timeline implements Tickable {

    /** {@code until} != null: a hold, not a frame. */
    private record Frame(int delay, Runnable action, BooleanSupplier until) {
    }

    private final Deque<Frame> frames = new ArrayDeque<>();
    private Runnable onDone = () -> {
    };
    private int wait = -1;
    private boolean done;

    /** Adds a frame that runs {@code delayTicks} after the previous one (0 = same tick). */
    public Timeline then(int delayTicks, Runnable action) {
        frames.addLast(new Frame(Math.max(0, delayTicks), action, null));
        return this;
    }

    /** Pause before the final step (or the next frame added later). */
    public Timeline pause(int ticks) {
        return then(ticks, () -> {
        });
    }

    /**
     * Holds the timeline here until {@code ready} is true. It is checked every tick, so a click releases it on the
     * next one; the next frame's delay counts from then.
     */
    public Timeline await(BooleanSupplier ready) {
        frames.addLast(new Frame(0, null, ready));
        return this;
    }

    public Timeline onDone(Runnable action) {
        this.onDone = action;
        return this;
    }

    @Override
    public boolean tick() {
        if (done) return false;
        while (!frames.isEmpty()) {
            Frame next = frames.peekFirst();
            if (next.until() != null) {
                if (!next.until().getAsBoolean()) return true;
                frames.pollFirst();
                continue;
            }
            if (wait < 0) wait = next.delay();
            if (wait > 0) {
                wait--;
                return true;
            }
            frames.pollFirst();
            wait = -1;
            next.action().run();
            if (done) return false; // the frame finished the timeline itself
        }
        complete();
        return false;
    }

    @Override
    public void finish() {
        frames.clear();
        complete();
    }

    private void complete() {
        if (done) return;
        done = true;
        onDone.run();
    }

    public boolean isDone() {
        return done;
    }
}
