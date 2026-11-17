package it.bamboo.battlepass.util;

import it.bamboo.battlepass.model.Pass;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class DatesTest {

    private static final ZoneId ROME = ZoneId.of("Europe/Rome");

    @Test
    void acceptsDateDateTimeAndIsoT() {
        assertEquals(Instant.parse("2026-11-30T23:00:00Z"), Dates.parse("2026-12-01", ROME));
        assertEquals(Instant.parse("2026-12-01T17:00:00Z"), Dates.parse("2026-12-01 18:00", ROME));
        assertEquals(Instant.parse("2026-12-01T17:00:00Z"), Dates.parse("2026-12-01T18:00", ROME));
        assertEquals(Instant.parse("2026-12-01T17:00:00Z"), Dates.parse("2026-12-01 18:00:59", ROME));
    }

    @Test
    void rejectsGarbage() {
        assertNull(Dates.parse("tomorrow", ROME));
        assertNull(Dates.parse("2026-13-01", ROME));
        assertNull(Dates.parse("  ", ROME));
    }

    @Test
    void formatRoundTrips() {
        Instant i = Dates.parse("2027-02-01 18:30", ROME);
        assertEquals("2027-02-01 18:30", Dates.format(i, ROME));
    }

    @Test
    void badZoneFallsBackToTheServerZone() {
        assertEquals(ZoneId.systemDefault(), Dates.zone("Not/AZone"));
        assertEquals(ZoneId.systemDefault(), Dates.zone(""));
    }

    @Test
    void passStatusFollowsTheWindow() {
        Pass p = new Pass("s");
        p.setEnabled(true);
        Instant start = Instant.parse("2026-12-01T00:00:00Z");
        p.setStart(start);
        p.setEnd(start.plus(Duration.ofDays(30)));
        assertEquals(Pass.Status.UPCOMING, p.status(start.minusSeconds(1)));
        assertEquals(Pass.Status.ACTIVE, p.status(start));
        assertEquals(Pass.Status.ENDED, p.status(start.plus(Duration.ofDays(30))));
        assertEquals(Duration.ofDays(1), p.timeLeft(start.plus(Duration.ofDays(29))));
        p.setEnabled(false);
        assertEquals(Pass.Status.DISABLED, p.status(start));
    }
}
