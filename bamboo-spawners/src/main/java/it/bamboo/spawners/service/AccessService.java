package it.bamboo.spawners.service;

import it.bamboo.core.BambooCore;
import it.bamboo.core.economy.Price;
import it.bamboo.core.economy.Transactions;
import it.bamboo.spawners.model.AccessRule;
import it.bamboo.spawners.model.Availability;
import it.bamboo.spawners.model.UnlockScope;
import org.bukkit.entity.Player;

import java.util.function.BooleanSupplier;

/**
 * Decides whether a player may use an {@link AccessRule} and runs the purchase with full rollback.
 * <p>
 * Purchase order (fail-first): access check, then credit consumption, then payment, then the state change.
 * If any later step fails, the earlier ones are undone: credits come back, money is refunded.
 */
public final class AccessService {

    public enum Denial {NONE, DISABLED, NO_PERMISSION, LOCKED}

    /** Result of {@link #purchase}: either denied by the rule, or the payment result. */
    public record Outcome(Denial denial, Transactions.Result payment) {
        public boolean ok() {
            return denial == Denial.NONE && payment != null && payment.ok();
        }
    }

    public static final String UNLOCK_PERMISSION_PREFIX = "bbspawners.unlock.";

    private final UnlockService unlocks;

    public AccessService(UnlockService unlocks) {
        this.unlocks = unlocks;
    }

    public Denial check(Player player, AccessRule rule, String unlockId) {
        if (!rule.enabled()) return Denial.DISABLED;
        return switch (rule.availability()) {
            case EVERYONE -> Denial.NONE;
            case PERMISSION -> rule.permission().isEmpty() || player.hasPermission(rule.permission())
                    ? Denial.NONE : Denial.NO_PERMISSION;
            case LOCKED -> player.hasPermission(UNLOCK_PERMISSION_PREFIX + unlockId) || unlocks.has(player.getUniqueId(), unlockId)
                    ? Denial.NONE : Denial.LOCKED;
        };
    }

    /** Credits a LOCKED/CREDIT rule needs for this player (0 if a permanent unlock or permission covers it). */
    public int creditsNeeded(Player player, AccessRule rule, String unlockId, int units) {
        if (rule.availability() != Availability.LOCKED || rule.scope() != UnlockScope.CREDIT) return 0;
        if (player.hasPermission(UNLOCK_PERMISSION_PREFIX + unlockId)) return 0;
        if (unlocks.get(player.getUniqueId(), unlockId).permanent()) return 0;
        return Math.max(1, units);
    }

    /**
     * @param priceMultiplier e.g. stack size or quantity; the rule's price is multiplied by it
     * @param creditUnits     credits consumed for CREDIT-scope rules (1 per spawner, or the quantity in the shop)
     * @param action          the state change; return false to abort (everything is rolled back)
     */
    public Outcome purchase(Player player, AccessRule rule, String unlockId, double priceMultiplier, int creditUnits, BooleanSupplier action) {
        Denial denial = check(player, rule, unlockId);
        if (denial != Denial.NONE) return new Outcome(denial, null);

        int credits = creditsNeeded(player, rule, unlockId, creditUnits);
        if (credits > 0 && !unlocks.consume(player.getUniqueId(), unlockId, credits)) {
            return new Outcome(Denial.LOCKED, null);
        }
        Price price = rule.price().multiply(priceMultiplier);
        Transactions.Result result = Transactions.purchase(player, price, BambooCore.get().currencies(), action);
        if (!result.ok() && credits > 0) unlocks.restore(player.getUniqueId(), unlockId, credits);
        return new Outcome(Denial.NONE, result);
    }
}
