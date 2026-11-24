package it.bamboo.casino.session;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TimelineTest {

    @Test
    void framesRunAfterTheirDelayThenTheFinalStep() {
        List<String> log = new ArrayList<>();
        Timeline t = new Timeline().then(0, () -> log.add("a")).then(2, () -> log.add("b")).onDone(() -> log.add("done"));
        assertTrue(t.tick()); // a runs, b starts waiting
        assertEquals(List.of("a"), log);
        assertTrue(t.tick());
        assertFalse(t.tick()); // b runs, nothing left: done in the same tick
        assertEquals(List.of("a", "b", "done"), log);
        assertFalse(t.tick());
        assertEquals(3, log.size());
    }

    @Test
    void finishSkipsFramesAndRunsTheFinalStepOnce() {
        List<String> log = new ArrayList<>();
        Timeline t = new Timeline().then(5, () -> log.add("frame")).onDone(() -> log.add("done"));
        t.tick();
        t.finish();
        t.finish();
        assertFalse(t.tick());
        assertEquals(List.of("done"), log);
        assertTrue(t.isDone());
    }

    @Test
    void awaitHoldsUntilReadyThenTheNextDelayCountsFromThere() {
        List<String> log = new ArrayList<>();
        boolean[] ready = {false};
        Timeline t = new Timeline().then(0, () -> log.add("a")).await(() -> ready[0]).then(1, () -> log.add("b"))
                .onDone(() -> log.add("done"));
        assertTrue(t.tick()); // a runs, then the hold
        for (int i = 0; i < 100; i++) assertTrue(t.tick());
        assertEquals(List.of("a"), log);
        ready[0] = true;
        assertTrue(t.tick()); // released, b waits its tick
        assertFalse(t.tick());
        assertEquals(List.of("a", "b", "done"), log);
    }

    @Test
    void finishDoesNotWaitForAHold() {
        List<String> log = new ArrayList<>();
        Timeline t = new Timeline().await(() -> false).then(0, () -> log.add("after")).onDone(() -> log.add("done"));
        assertTrue(t.tick());
        t.finish();
        assertEquals(List.of("done"), log);
        // An open hold is passed in the same tick.
        List<String> open = new ArrayList<>();
        assertFalse(new Timeline().await(() -> true).then(0, () -> open.add("after")).onDone(() -> open.add("done")).tick());
        assertEquals(List.of("after", "done"), open);
    }

    @Test
    void aFrameCanFinishItsOwnTimeline() {
        List<String> log = new ArrayList<>();
        Timeline t = new Timeline();
        t.then(0, t::finish).then(0, () -> log.add("never")).onDone(() -> log.add("done"));
        assertFalse(t.tick());
        assertEquals(List.of("done"), log);
    }
}
