package it.bamboo.spawners.service;

import it.bamboo.core.BambooCore;
import it.bamboo.core.economy.Transactions;
import it.bamboo.spawners.BambooSpawners;
import it.bamboo.spawners.api.SpawnerInfo;
import it.bamboo.spawners.api.event.SpawnerUpgradeEvent;
import it.bamboo.spawners.model.AccessRule;
import it.bamboo.spawners.model.Feature;
import it.bamboo.spawners.model.LevelTrack;
import it.bamboo.spawners.model.SpawnerData;
import it.bamboo.spawners.model.SpawnerLevel;
import it.bamboo.spawners.model.StorageTier;
import it.bamboo.spawners.model.UnlockIds;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

/**
 * Level upgrades and feature purchases. Every check, price and availability comes from {@code upgrades.yml}
 * (editable in game). Costs are multiplied by the stack size when configured, so a stack of 64 pays for 64 upgrades.
 */
public final class UpgradeService {

    public enum Result {OK, MAX_LEVEL, DENIED, PAYMENT_FAILED, CANCELLED, ALREADY_OWNED, REQUIRES_VIRTUAL, NOT_OWNER}

    private final BambooSpawners plugin;

    public UpgradeService(BambooSpawners plugin) {
        this.plugin = plugin;
    }

    /** True if the player may manage this spawner (owner, unowned natural spawner, or bypass permission). */
    public boolean canManage(Player p, SpawnerData d) {
        if (p.hasPermission("bbspawners.bypass.owner")) return true;
        if (d.owner() == null) return true;
        return !plugin.settings().ownerOnlyMenu || d.isOwner(p.getUniqueId());
    }

    public double levelMultiplier(SpawnerData d) {
        return plugin.upgrades().scaleLevelCost() ? d.stack() : 1;
    }

    public double featureMultiplier(SpawnerData d) {
        return plugin.upgrades().scaleFeatureCost() ? d.stack() : 1;
    }

    public Result upgradeLevel(Player p, SpawnerData d) {
        if (!canManage(p, d)) return Result.NOT_OWNER;
        LevelTrack track = plugin.upgrades().track(d.type());
        int current = Math.min(d.level(), track.maxLevel());
        SpawnerLevel next = track.next(current);
        if (next == null) return Result.MAX_LEVEL;

        SpawnerUpgradeEvent event = new SpawnerUpgradeEvent(SpawnerInfo.of(d, track.maxLevel()), p,
                SpawnerUpgradeEvent.Type.LEVEL, current, next.level());
        Bukkit.getPluginManager().callEvent(event);
        if (event.isCancelled()) return Result.CANCELLED;

        String unlockId = UnlockIds.level(next.level());
        AccessService.Outcome outcome = plugin.access().purchase(p, next.rule(), unlockId, levelMultiplier(d), 1, () -> {
            if (!plugin.registry().isLive(d) || d.level() != current) return false; // changed meanwhile: abort + refund
            d.setLevel(next.level());
            return true;
        });
        return finish(p, d, outcome, next.rule(), unlockId);
    }

    public double storageMultiplier(SpawnerData d) {
        return plugin.upgrades().scaleStorageCost() ? d.stack() : 1;
    }

    /** Buys the next storage upgrade tier (more virtual storage slots). */
    public Result upgradeStorage(Player p, SpawnerData d) {
        if (!canManage(p, d)) return Result.NOT_OWNER;
        if (!d.hasVirtualStorage()) return Result.REQUIRES_VIRTUAL;
        int current = Math.min(d.storageTier(), plugin.upgrades().maxStorageTier());
        StorageTier next = plugin.upgrades().storageTier(current + 1);
        if (next == null) return Result.MAX_LEVEL;

        int level = Math.min(d.level(), plugin.upgrades().track(d.type()).maxLevel());
        SpawnerUpgradeEvent event = new SpawnerUpgradeEvent(SpawnerInfo.of(d, plugin.upgrades().track(d.type()).maxLevel()), p,
                SpawnerUpgradeEvent.Type.STORAGE, level, level);
        Bukkit.getPluginManager().callEvent(event);
        if (event.isCancelled()) return Result.CANCELLED;

        String unlockId = UnlockIds.storage(next.tier());
        AccessService.Outcome outcome = plugin.access().purchase(p, next.rule(), unlockId, storageMultiplier(d), 1, () -> {
            if (!plugin.registry().isLive(d) || Math.min(d.storageTier(), plugin.upgrades().maxStorageTier()) != current) return false;
            d.setStorageTier(next.tier());
            return true;
        });
        return finish(p, d, outcome, next.rule(), unlockId);
    }

    public Result buyFeature(Player p, SpawnerData d, Feature feature) {
        if (!canManage(p, d)) return Result.NOT_OWNER;
        if (has(d, feature)) return Result.ALREADY_OWNED;
        if (feature.requiresVirtual() && !d.hasVirtualStorage()) return Result.REQUIRES_VIRTUAL;

        int level = Math.min(d.level(), plugin.upgrades().track(d.type()).maxLevel());
        SpawnerUpgradeEvent.Type type = switch (feature) {
            case VIRTUAL_STORAGE -> SpawnerUpgradeEvent.Type.VIRTUAL_STORAGE;
            case CHEST_LINK -> SpawnerUpgradeEvent.Type.CHEST_LINK;
            case FILTER -> SpawnerUpgradeEvent.Type.FILTER;
        };
        SpawnerUpgradeEvent event = new SpawnerUpgradeEvent(SpawnerInfo.of(d, plugin.upgrades().track(d.type()).maxLevel()), p, type, level, level);
        Bukkit.getPluginManager().callEvent(event);
        if (event.isCancelled()) return Result.CANCELLED;

        AccessRule rule = plugin.upgrades().feature(feature);
        String unlockId = UnlockIds.feature(feature);
        AccessService.Outcome outcome = plugin.access().purchase(p, rule, unlockId, featureMultiplier(d), 1, () -> {
            if (!plugin.registry().isLive(d) || has(d, feature)) return false;
            switch (feature) {
                case VIRTUAL_STORAGE -> d.setVirtualStorage(true);
                case CHEST_LINK -> d.setChestLink(true);
                case FILTER -> d.setFilter(true);
            }
            return true;
        });
        return finish(p, d, outcome, rule, unlockId);
    }

    public static boolean has(SpawnerData d, Feature f) {
        return switch (f) {
            case VIRTUAL_STORAGE -> d.hasVirtualStorage();
            case CHEST_LINK -> d.hasChestLink();
            case FILTER -> d.hasFilter();
        };
    }

    private Result finish(Player p, SpawnerData d, AccessService.Outcome outcome, AccessRule rule, String unlockId) {
        if (outcome.denial() != AccessService.Denial.NONE) {
            plugin.feedback().denied(p, outcome.denial(), rule, unlockId);
            return Result.DENIED;
        }
        if (!outcome.payment().ok()) {
            Transactions.notify(p, outcome.payment(), BambooCore.get().currencies());
            return Result.PAYMENT_FAILED;
        }
        if (d.owner() == null && plugin.settings().claimOnPurchase) plugin.registry().setOwner(d, p.getUniqueId());
        plugin.lifecycle().changed(d);
        return Result.OK;
    }
}
