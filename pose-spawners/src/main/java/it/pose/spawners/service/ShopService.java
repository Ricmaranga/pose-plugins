package it.pose.spawners.service;

import it.pose.core.PoseCore;
import it.pose.core.economy.Transactions;
import it.pose.core.util.BlockPos;
import it.pose.core.util.Players;
import it.pose.spawners.PoseSpawners;
import it.pose.spawners.api.SpawnerInfo;
import it.pose.spawners.api.event.SpawnerPurchaseEvent;
import it.pose.spawners.model.ShopEntry;
import it.pose.spawners.model.UnlockIds;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/**
 * Shop purchases: space check, event, then fail-first payment (price x quantity) and delivery.
 * The space check runs before charging, so a full inventory never costs money.
 */
public final class ShopService {

    public enum Result {OK, DISABLED_TYPE, NO_SPACE, DENIED, PAYMENT_FAILED, CANCELLED}

    private final PoseSpawners plugin;

    public ShopService(PoseSpawners plugin) {
        this.plugin = plugin;
    }

    public Result buy(Player p, ShopEntry entry, int quantity) {
        int qty = Math.max(1, Math.min(plugin.settings().maxPurchase, quantity));
        if (!plugin.settings().isAllowed(entry.type())) return Result.DISABLED_TYPE;
        ItemStack item = plugin.items().create(entry.type(), entry.level(), 1);
        if (Players.spaceFor(p, item) < qty) {
            plugin.messages().send(p, "shop.no-space", "amount", qty);
            return Result.NO_SPACE;
        }
        int max = plugin.upgrades().track(entry.type()).maxLevel();
        SpawnerInfo info = new SpawnerInfo(BlockPos.of(p.getLocation()), entry.type(), Math.min(entry.level(), max), max, qty,
                p.getUniqueId(), false, false);
        SpawnerPurchaseEvent event = new SpawnerPurchaseEvent(info, p, entry.id(), qty);
        Bukkit.getPluginManager().callEvent(event);
        if (event.isCancelled()) return Result.CANCELLED;

        String unlockId = UnlockIds.shop(entry.id());
        AccessService.Outcome outcome = plugin.access().purchase(p, entry.rule(), unlockId, qty, qty, () -> {
            if (Players.spaceFor(p, item) < qty) return false; // inventory changed since the check: refund
            Players.giveOrDrop(p, item, qty);
            return true;
        });
        if (outcome.denial() != AccessService.Denial.NONE) {
            plugin.feedback().denied(p, outcome.denial(), entry.rule(), unlockId);
            return Result.DENIED;
        }
        if (!outcome.payment().ok()) {
            Transactions.notify(p, outcome.payment(), PoseCore.get().currencies());
            return Result.PAYMENT_FAILED;
        }
        plugin.messages().send(p, "shop.bought", "amount", qty, "type", plugin.names().entity(entry.type()), "level", info.level());
        return Result.OK;
    }
}
