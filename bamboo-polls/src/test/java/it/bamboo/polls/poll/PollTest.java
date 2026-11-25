package it.bamboo.polls.poll;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PollTest {

    private static final UUID A = UUID.randomUUID(), B = UUID.randomUUID(), C = UUID.randomUUID();

    private static Poll poll(int options) {
        Poll p = new Poll(1, "Next event?", 0);
        for (int i = 0; i < options; i++) p.addOption("Option " + (i + 1), "", 10);
        return p;
    }

    @Test
    void aVoteCountsOnceAndCanBeChanged() {
        Poll p = poll(3);
        assertEquals(Poll.Refusal.NOT_OPEN, p.vote(A, "a", List.of(0), 1), "drafts take no votes");
        p.start(100);
        assertNull(p.vote(A, "a", List.of(0), 101));
        assertNull(p.vote(A, "a", List.of(2), 102));
        assertNull(p.vote(B, "b", List.of(2), 103));
        assertEquals(2, p.voters());
        assertEquals(List.of(0, 0, 2), List.of(p.counts()[0], p.counts()[1], p.counts()[2]));
        assertEquals(1.0, p.share(2));
        assertEquals(List.of(2), p.winners());
        assertTrue(p.withdraw(A));
        assertEquals(1, p.voters());
    }

    @Test
    void finalVotesStay() {
        Poll p = poll(2);
        p.changeVote(false);
        p.start(0);
        assertNull(p.vote(A, "a", List.of(1), 1));
        assertEquals(Poll.Refusal.FINAL, p.vote(A, "a", List.of(0), 2));
        assertFalse(p.withdraw(A));
        assertTrue(p.vote(A).has(1));
    }

    @Test
    void severalChoicesUpToTheLimit() {
        Poll p = poll(4);
        p.choices(2);
        p.start(0);
        assertEquals(Poll.Refusal.TOO_MANY, p.vote(A, "a", List.of(0, 1, 2), 1));
        assertEquals(Poll.Refusal.NO_CHOICE, p.vote(A, "a", List.of(), 1));
        assertEquals(Poll.Refusal.UNKNOWN_OPTION, p.vote(A, "a", List.of(7), 1));
        assertNull(p.vote(A, "a", List.of(1, 0, 1), 1)); // duplicates collapse
        assertEquals(List.of(0, 1), p.vote(A).choices());
        assertNull(p.vote(B, "b", List.of(0), 2));
        // Shares are per voter, so they can add up to more than 100%.
        assertEquals(1.0, p.share(0));
        assertEquals(0.5, p.share(1));
    }

    @Test
    void tiesHaveSeveralWinnersAndNoVotesNone() {
        Poll p = poll(3);
        p.start(0);
        assertTrue(p.winners().isEmpty());
        p.vote(A, "a", List.of(0), 1);
        p.vote(B, "b", List.of(2), 1);
        assertEquals(List.of(0, 2), p.winners());
        p.vote(C, "c", List.of(2), 1);
        assertEquals(List.of(2), p.winners());
    }

    @Test
    void resultsShowAsTheRulesSay() {
        Poll p = poll(2);
        p.start(0);
        assertFalse(p.resultsVisible(A, false), "after-vote by default");
        assertTrue(p.resultsVisible(A, true), "admins always");
        p.vote(A, "a", List.of(0), 1);
        assertTrue(p.resultsVisible(A, false));
        p.results(Poll.Results.AFTER_END);
        assertFalse(p.resultsVisible(A, false));
        p.results(Poll.Results.ALWAYS);
        assertTrue(p.resultsVisible(B, false));
        p.results(Poll.Results.AFTER_END);
        p.end(5);
        assertTrue(p.resultsVisible(B, false), "everyone once it ended");
    }

    @Test
    void itEndsOnTimeAndItsLengthCanMove() {
        Poll p = poll(2);
        p.duration(1000);
        p.start(500);
        assertEquals(1500, p.ends());
        assertEquals(400, p.timeLeft(1100));
        assertFalse(p.due(1499));
        assertTrue(p.due(1500));
        p.duration(5000);
        assertEquals(5500, p.ends(), "a new length counts from the start");
        p.duration(0);
        assertEquals(0, p.ends());
        assertEquals(-1, p.timeLeft(9999));
        assertFalse(p.due(Long.MAX_VALUE));
        p.end(600);
        assertThrows(IllegalStateException.class, () -> p.end(700));
        assertThrows(IllegalStateException.class, () -> p.start(700));
    }

    @Test
    void optionsAndRulesLockWhenItStarts() {
        Poll p = poll(2);
        p.choices(5);
        assertEquals(2, p.choices(), "no more picks than options");
        assertFalse(p.addOption("x", "", 2), "the limit");
        p.start(0);
        assertFalse(p.addOption("late", "", 10));
        assertFalse(p.removeOption(0));
        p.choices(1);
        assertEquals(2, p.choices());
        assertTrue(p.renameOption(0, "Fixed typo"));
        assertEquals("Fixed typo", p.options().get(0).text());
        assertTrue(p.iconOption(1, "DIAMOND"));
    }

    @Test
    void aRewardIsGivenOnce() {
        Poll p = poll(2);
        assertTrue(p.markRewarded(A));
        assertFalse(p.markRewarded(A));
    }

    @Test
    void longTextsAreClipped() {
        Poll p = new Poll(1, "x".repeat(500), 0);
        assertEquals(Poll.MAX_QUESTION, p.question().length());
        p.addOption("y".repeat(500), "", 5);
        assertEquals(Poll.MAX_OPTION, p.options().get(0).text().length());
    }
}
