package it.bamboo.spawners.service;

import it.bamboo.spawners.BambooSpawners;
import it.bamboo.spawners.model.AccessRule;
import it.bamboo.spawners.model.Feature;
import it.bamboo.spawners.model.LevelTrack;
import it.bamboo.spawners.model.ShopEntry;
import it.bamboo.spawners.model.StorageTier;
import it.bamboo.spawners.model.UnlockIds;
import it.bamboo.spawners.model.UnlockScope;

import java.util.ArrayList;
import java.util.List;

/** Maps unlock ids ({@code level-3}, {@code virtual-storage}, {@code shop-blaze}) back to the rules that use them. */
public final class UnlockRules {

    private UnlockRules() {
    }

    /** The rule behind an unlock id, or null if no level / feature / shop entry uses it. */
    public static AccessRule ruleOf(BambooSpawners plugin, String unlockId) {
        String id = UnlockIds.normalize(unlockId);
        Feature f = Feature.byKey(id);
        if (f != null) return plugin.upgrades().feature(f);
        if (id.startsWith("level-")) {
            int level;
            try {
                level = Integer.parseInt(id.substring("level-".length()));
            } catch (NumberFormatException e) {
                return null;
            }
            if (level < 2) return null;
            // The default track is the reference; per-mob tracks are checked if the default is shorter.
            LevelTrack def = plugin.upgrades().defaultTrack();
            if (level <= def.maxLevel()) return def.get(level).rule();
            for (LevelTrack t : plugin.upgrades().tracks()) {
                if (level <= t.maxLevel()) return t.get(level).rule();
            }
            return null;
        }
        if (id.startsWith("storage-")) {
            try {
                StorageTier t = plugin.upgrades().storageTier(Integer.parseInt(id.substring("storage-".length())));
                return t == null ? null : t.rule();
            } catch (NumberFormatException e) {
                return null;
            }
        }
        if (id.startsWith("shop-")) {
            ShopEntry e = plugin.shop().entry(id.substring("shop-".length()));
            return e == null ? null : e.rule();
        }
        return null;
    }

    /** Scope used by {@code /spawners unlock} for this id (PLAYER when unknown). */
    public static UnlockScope scopeOf(BambooSpawners plugin, String unlockId) {
        AccessRule r = ruleOf(plugin, unlockId);
        return r == null ? UnlockScope.PLAYER : r.scope();
    }

    /** Every valid unlock id (for tab completion and validation). */
    public static List<String> allIds(BambooSpawners plugin) {
        List<String> ids = new ArrayList<>();
        for (Feature f : Feature.values()) ids.add(UnlockIds.feature(f));
        for (int l = 2; l <= plugin.upgrades().highestLevel(); l++) ids.add(UnlockIds.level(l));
        for (StorageTier t : plugin.upgrades().storageTiers()) ids.add(UnlockIds.storage(t.tier()));
        for (ShopEntry e : plugin.shop().allEntries()) ids.add(UnlockIds.shop(e.id()));
        return ids;
    }
}
