package it.bamboo.spawners.gui;

import it.bamboo.core.gui.GuiButton;
import it.bamboo.core.gui.ItemTemplate;
import it.bamboo.core.gui.BambooGui;
import it.bamboo.core.util.Numbers;
import it.bamboo.spawners.BambooSpawners;
import it.bamboo.spawners.config.GuiConfig;
import it.bamboo.spawners.model.AccessRule;
import it.bamboo.spawners.model.Feature;
import it.bamboo.spawners.model.LevelTrack;
import it.bamboo.spawners.model.SpawnerData;
import it.bamboo.spawners.model.SpawnerLevel;
import it.bamboo.spawners.model.UnlockIds;
import it.bamboo.spawners.service.AccessService;
import it.bamboo.spawners.service.UpgradeService;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;

import java.util.Locale;

/**
 * The menu opened by right-clicking a spawner: info, level upgrade, virtual storage and chest link.
 * Every button comes from {@code gui.yml} ({@code spawner-menu.*}) and shows the live state for this player
 * (available, locked, needs permission, disabled, max level).
 */
public final class SpawnerMenu extends BambooGui<BambooSpawners> implements SpawnerView {

    private static final String MENU = "spawner-menu";
    private final SpawnerData data;

    public SpawnerMenu(BambooSpawners plugin, Player viewer, SpawnerData data) {
        super(plugin, viewer, plugin.guiConfig().title(MENU, "&8{type} Spawner")
                .replace("{type}", plugin.names().entity(data.type())), plugin.guiConfig().rows(MENU, 3));
        this.data = data;
    }

    @Override
    public SpawnerData data() {
        return data;
    }

    @Override
    public void refreshView() {
        refresh();
    }

    @Override
    public void closeView() {
        close();
    }

    @Override
    protected void build() {
        if (!plugin.registry().isLive(data)) {
            abort(plugin.messages().get("spawner.gone"));
            return;
        }
        GuiConfig g = plugin.guiConfig();
        LevelTrack track = plugin.upgrades().track(data.type());
        int level = Math.min(data.level(), track.maxLevel());
        SpawnerLevel cur = track.get(level);
        Ph base = statsPlaceholders(cur, "")
                .put("type", plugin.names().entity(data.type()))
                .put("level", level)
                .put("max_level", track.maxLevel())
                .put("stack", data.stack())
                .put("max_stack", plugin.limits().maxStack(viewer))
                .put("owner", ownerName())
                .put("mode", plugin.messages().raw(data.hasVirtualStorage() ? "spawner.mode-virtual" : "spawner.mode-normal", ""))
                .put("storage_used", data.storage().usedSlots())
                .put("storage_max", data.storage().capacity())
                .put("xp", Numbers.compact(data.storage().xp()))
                .put("chest", data.linkedChest() == null ? plugin.messages().raw("spawner.no-chest", "none") : data.linkedChest().describe());

        setButton(g.template(MENU + ".info", ItemTemplate.of(4, Material.SPAWNER, "&e{type} Spawner")).toBuilder(base.array()).build());
        setButton(g.template(MENU + ".stack", ItemTemplate.of(10, Material.CHEST_MINECART, "&fStack x{stack}")).toBuilder(base.array()).build());

        buildUpgrade(g, track, level, cur, base);
        buildStorage(g, base);
        buildChestLink(g, base);

        setButton(g.template(MENU + ".close", ItemTemplate.of(22, Material.BARRIER, "&cClose")).toBuilder(base.array())
                .onClick(e -> close()).build());
        Material filler = g.filler(MENU, Material.BLACK_STAINED_GLASS_PANE);
        if (!filler.isAir()) fillEmpty(GuiButton.filler(0, filler));
    }

    private void buildUpgrade(GuiConfig g, LevelTrack track, int level, SpawnerLevel cur, Ph base) {
        SpawnerLevel next = track.next(level);
        if (next == null) {
            setButton(g.template(MENU + ".upgrade-max", ItemTemplate.of(12, Material.NETHER_STAR, "&6Max level")).toBuilder(base.array()).build());
            return;
        }
        String unlockId = UnlockIds.level(next.level());
        AccessService.Denial denial = plugin.access().check(viewer, next.rule(), unlockId);
        Ph ph = Ph.of().putAll(base).putAll(statsPlaceholders(next, "next_"))
                .put("next_level", next.level())
                .put("unlock", unlockId)
                .put("credits", plugin.unlocks().get(viewer.getUniqueId(), unlockId).credits())
                .put("costs", plugin.feedback().costLines(next.rule().price().multiply(plugin.upgradeService().levelMultiplier(data))))
                .put("stack_note", data.stack() > 1 && plugin.upgrades().scaleLevelCost()
                        ? plugin.messages().raw("spawner.stack-note", " (x{stack})").replace("{stack}", String.valueOf(data.stack())) : "");
        String key = switch (denial) {
            case NONE -> "upgrade";
            case LOCKED -> "upgrade-locked";
            case NO_PERMISSION -> "upgrade-no-permission";
            case DISABLED -> "upgrade-disabled";
        };
        GuiButton.Builder b = g.template(MENU + "." + key, ItemTemplate.of(12, Material.EXPERIENCE_BOTTLE, "&aUpgrade")).toBuilder(ph.array());
        if (denial == AccessService.Denial.NONE) {
            b.onLeft(e -> {
                UpgradeService.Result r = plugin.upgradeService().upgradeLevel(viewer, data);
                if (r == UpgradeService.Result.OK) {
                    plugin.messages().send(viewer, "upgrade.level-done", "level", data.level(), "type", plugin.names().entity(data.type()));
                }
                refresh();
            });
        }
        setButton(b.build());
    }

    private void buildStorage(GuiConfig g, Ph base) {
        if (data.hasVirtualStorage()) {
            setButton(g.template(MENU + ".storage-open", ItemTemplate.of(14, Material.CHEST, "&6Virtual storage")).toBuilder(base.array())
                    .onLeft(e -> navigate(() -> new StorageMenu(plugin, viewer, data, 0))).build());
            return;
        }
        featureButton(g, base, Feature.VIRTUAL_STORAGE, "storage", 14, Material.ENDER_CHEST);
    }

    private void buildChestLink(GuiConfig g, Ph base) {
        if (!data.hasVirtualStorage()) {
            if (plugin.upgrades().feature(Feature.CHEST_LINK).enabled()) {
                setButton(g.template(MENU + ".chest-link-requires", ItemTemplate.of(16, Material.HOPPER, "&7Chest link")).toBuilder(base.array()).build());
            }
            return;
        }
        if (data.hasChestLink()) {
            setButton(g.template(MENU + ".chest-link", ItemTemplate.of(16, Material.HOPPER, "&bChest link")).toBuilder(base.array())
                    .onLeft(e -> {
                        close();
                        plugin.chestLinks().start(viewer, data);
                    })
                    .onRight(e -> {
                        plugin.chestLinks().unlink(data);
                        plugin.messages().send(viewer, "chest-link.unlinked");
                        plugin.views().now(data);
                    }).build());
            return;
        }
        featureButton(g, base, Feature.CHEST_LINK, "chest-link", 16, Material.HOPPER);
    }

    /** Buy / locked / no-permission / disabled variants of a feature button. */
    private void featureButton(GuiConfig g, Ph base, Feature feature, String prefix, int defSlot, Material defMat) {
        AccessRule rule = plugin.upgrades().feature(feature);
        if (!rule.enabled() && !g.flag(MENU + ".show-disabled-features", false)) return;
        String unlockId = UnlockIds.feature(feature);
        AccessService.Denial denial = plugin.access().check(viewer, rule, unlockId);
        Ph ph = Ph.of().putAll(base)
                .put("unlock", unlockId)
                .put("credits", plugin.unlocks().get(viewer.getUniqueId(), unlockId).credits())
                .put("costs", plugin.feedback().costLines(rule.price().multiply(plugin.upgradeService().featureMultiplier(data))));
        String key = prefix + "-" + switch (denial) {
            case NONE -> "buy";
            default -> denial.name().toLowerCase(Locale.ROOT).replace('_', '-');
        };
        GuiButton.Builder b = g.template(MENU + "." + key, ItemTemplate.of(defSlot, defMat, "&d" + feature.displayName())).toBuilder(ph.array());
        if (denial == AccessService.Denial.NONE) {
            b.onLeft(e -> {
                UpgradeService.Result r = plugin.upgradeService().buyFeature(viewer, data, feature);
                switch (r) {
                    case OK -> plugin.messages().send(viewer, "upgrade.feature-done", "feature", plugin.messages().raw("features." + feature.key(), feature.displayName()));
                    case REQUIRES_VIRTUAL -> plugin.messages().send(viewer, "upgrade.requires-virtual");
                    default -> {
                    }
                }
                refresh();
            });
        }
        setButton(b.build());
    }

    /** Stats of a level as placeholders; {@code prefix} is "" for current and "next_" for the next level. */
    private Ph statsPlaceholders(SpawnerLevel l, String prefix) {
        int stack = data.stack();
        long mobs = Math.min((long) l.spawnCount() * stack,
                data.hasVirtualStorage() ? Long.MAX_VALUE : Math.max(l.spawnCount(), plugin.settings().maxSpawnCount));
        long slots = plugin.settings().capacityScalesWithStack ? (long) l.storageSlots() * stack : l.storageSlots();
        return Ph.of()
                .put(prefix + "min_delay", seconds(l.minDelay()))
                .put(prefix + "max_delay", seconds(l.maxDelay()))
                .put(prefix + "mobs", mobs)
                .put(prefix + "range", l.playerRange())
                .put(prefix + "nearby", l.maxNearby())
                .put(prefix + "slots", slots);
    }

    private static String seconds(int ticks) {
        double s = ticks / 20.0;
        return s == Math.rint(s) ? String.valueOf((long) s) : String.format(Locale.US, "%.1f", s);
    }

    private String ownerName() {
        if (data.owner() == null) return plugin.messages().raw("spawner.no-owner", "-");
        OfflinePlayer op = Bukkit.getOfflinePlayer(data.owner());
        return op.getName() == null ? data.owner().toString().substring(0, 8) : op.getName();
    }
}
