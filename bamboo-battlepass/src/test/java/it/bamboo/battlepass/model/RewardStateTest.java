package it.bamboo.battlepass.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RewardStateTest {

    private static Reward reward() {
        Reward r = new Reward();
        r.addCommand("say hi");
        return r;
    }

    @Test
    void missingOrEmptyRewardIsNone() {
        assertEquals(RewardState.NONE, RewardState.of(null, 1, Lane.FREE, 5, false, false));
        Reward onlyName = new Reward();
        onlyName.setName("&fJust a name");
        assertEquals(RewardState.NONE, RewardState.of(onlyName, 1, Lane.FREE, 5, false, false));
    }

    @Test
    void levelNotReachedIsLockedEvenWithPremium() {
        assertEquals(RewardState.LOCKED, RewardState.of(reward(), 6, Lane.FREE, 5, true, false));
        assertEquals(RewardState.LOCKED, RewardState.of(reward(), 6, Lane.PREMIUM, 5, true, false));
    }

    @Test
    void premiumLaneNeedsPremium() {
        assertEquals(RewardState.PREMIUM_REQUIRED, RewardState.of(reward(), 3, Lane.PREMIUM, 5, false, false));
        assertEquals(RewardState.CLAIMABLE, RewardState.of(reward(), 3, Lane.PREMIUM, 5, true, false));
        assertEquals(RewardState.CLAIMABLE, RewardState.of(reward(), 3, Lane.FREE, 5, false, false));
    }

    @Test
    void claimedWinsOverEverythingElse() {
        assertEquals(RewardState.CLAIMED, RewardState.of(reward(), 3, Lane.PREMIUM, 5, false, true));
        assertEquals(RewardState.CLAIMED, RewardState.of(reward(), 9, Lane.FREE, 5, false, true));
    }

    @Test
    void claimingTwiceIsRefusedByTheProgress() {
        PassProgress p = new PassProgress();
        assertTrue(p.markClaimed(3, Lane.FREE));
        assertFalse(p.markClaimed(3, Lane.FREE));
        assertFalse(p.isClaimed(3, Lane.PREMIUM));
    }

    @Test
    void xpNeverGoesNegativeAndResetKeepsPremium() {
        PassProgress p = new PassProgress();
        p.addXp(30);
        p.addXp(-100);
        assertEquals(0, p.xp());
        p.addXp(Long.MAX_VALUE);
        p.addXp(10);
        assertEquals(Long.MAX_VALUE, p.xp());

        p.setPremium(true);
        p.markClaimed(1, Lane.FREE);
        p.resetProgress();
        assertEquals(0, p.xp());
        assertFalse(p.isClaimed(1, Lane.FREE));
        assertTrue(p.premium());
    }
}
