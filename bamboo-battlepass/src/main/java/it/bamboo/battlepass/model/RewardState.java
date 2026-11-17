package it.bamboo.battlepass.model;

/** How a reward slot looks to a player, and whether clicking it claims. */
public enum RewardState {
    /** No reward at this level in this lane. */
    NONE,
    /** Level not reached yet. */
    LOCKED,
    /** Level reached, premium lane, player has no premium. */
    PREMIUM_REQUIRED,
    CLAIMABLE,
    CLAIMED;

    public static RewardState of(Reward reward, int level, Lane lane, int playerLevel, boolean premium, boolean claimed) {
        if (reward == null || reward.isEmpty()) return NONE;
        if (claimed) return CLAIMED;
        if (level > playerLevel) return LOCKED;
        if (lane == Lane.PREMIUM && !premium) return PREMIUM_REQUIRED;
        return CLAIMABLE;
    }
}
