package it.bamboo.spawners.service;

import it.bamboo.core.BambooCore;
import it.bamboo.core.economy.Transactions;
import it.bamboo.core.util.BlockPos;
import it.bamboo.core.util.Players;
import it.bamboo.spawners.BambooSpawners;
import it.bamboo.spawners.api.SpawnerInfo;
import it.bamboo.spawners.api.event.SpawnerPurchaseEvent;
import it.bamboo.spawners.model.ShopEntry;
import it.bamboo.spawners.model.UnlockIds;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/**
 * Shop purchases: space check, event, then fail-first payment (price x quantity, minus the bulk discount)
 * and delivery. The space check runs before charging, so a full inventory never costs money.
 */
public final class ShopService {

    public enum Result {OK, DISABLED_TYPE, NO_SPACE, DENIED, PAYMENT_FAILED, CANCELLED}

    private final BambooSpawners plugin;

    public ShopService(BambooSpawners plugin) {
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
        double priceFactor = qty * plugin.shop().discountsFor(entry).factor(qty);
        AccessService.Outcome outcome = plugin.access().purchase(p, entry.rule(), unlockId, priceFactor, qty, () -> {
            if (Players.spaceFor(p, item) < qty) return false; // inventory changed since the check: refund
            Players.giveOrDrop(p, item, qty);
            return true;
        });
        if (outcome.denial() != AccessService.Denial.NONE) {
            plugin.feedback().denied(p, outcome.denial(), entry.rule(), unlockId);
            return Result.DENIED;
        }
        if (!outcome.payment().ok()) {
            Transactions.notify(p, outcome.payment(), BambooCore.get().currencies());
            return Result.PAYMENT_FAILED;
        }
        plugin.messages().send(p, "shop.bought", "amount", qty, "type", plugin.names().entity(entry.type()), "level", info.level());
        return Result.OK;
    }
}
