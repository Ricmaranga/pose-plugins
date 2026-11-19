package it.bamboo.casino.session;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * A scripted animation: frames that each wait a number of ticks, then a final step. Games decide the outcome before
 * building the timeline, so frames only draw; {@link #finish()} skips them and runs the final step (which renders the
 * result and pays), and the final step runs exactly once either way.
 */
public final class Timeline implements Tickable {

    private record Frame(int delay, Runnable action) {
    }

    private final Deque<Frame> frames = new ArrayDeque<>();
    private Runnable onDone = () -> {
    };
    private int wait = -1;
    private boolean done;

    /** Adds a frame that runs {@code delayTicks} after the previous one (0 = same tick). */
    public Timeline then(int delayTicks, Runnable action) {
        frames.addLast(new Frame(Math.max(0, delayTicks), action));
        return this;
    }

    /** Pause before the final step (or the next frame added later). */
    public Timeline pause(int ticks) {
        return then(ticks, () -> {
        });
    }

    public Timeline onDone(Runnable action) {
        this.onDone = action;
        return this;
    }

    @Override
    public boolean tick() {
        if (done) return false;
        while (!frames.isEmpty()) {
            if (wait < 0) wait = frames.peekFirst().delay();
            if (wait > 0) {
                wait--;
                return true;
            }
            Frame f = frames.pollFirst();
            wait = -1;
            f.action().run();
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
