package it.bamboo.minions.gui;

import it.bamboo.core.BambooCore;
import it.bamboo.core.gui.ConfirmGui;
import it.bamboo.core.gui.GuiButton;
import it.bamboo.core.gui.GuiConfig;
import it.bamboo.core.gui.ItemTemplate;
import it.bamboo.core.text.Text;
import it.bamboo.core.util.Numbers;
import it.bamboo.minions.BambooMinions;
import it.bamboo.minions.MinionsSettings;
import it.bamboo.minions.Roman;
import it.bamboo.minions.Words;
import it.bamboo.minions.model.Field;
import it.bamboo.minions.model.Growth;
import it.bamboo.minions.model.Minion;
import it.bamboo.minions.model.MinionType;
import it.bamboo.minions.model.Production;
import it.bamboo.minions.model.Tier;
import it.bamboo.minions.model.Upgrade;
import it.bamboo.minions.service.MinionService;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * A minion's menu, opened by right-clicking it. Redraws by itself after every harvest.
 * <pre>
 *  ·  ·  ·  · [info] ·  ·  ·  ·
 *  ·  s  s  s  s  s  s  s filter    what it holds: click takes a stack, shift-click all of it
 *  ·  ■  ■  ■  ■  ■  ■  ■  ·        how full it is
 *  · collect · sell · upgrade · fertilizer ·
 *  close · upgrades · field · earnings · pick up
 * </pre>
 */
public final class MinionMenu extends MinionsGui {

    public static final String MENU = "minion";
    private static final int INFO = 4, FILTER = 17, COLLECT = 28, SELL = 30, UPGRADE = 32, FERTILIZE = 34,
            CLOSE = 36, UPGRADES = 38, FIELD = 40, EARNINGS = 42, PICKUP = 44;
    private static final int[] STORAGE = {10, 11, 12, 13, 14, 15, 16};
    private static final int[] BAR = {19, 20, 21, 22, 23, 24, 25};

    private final UUID id;

    public MinionMenu(BambooMinions plugin, Player viewer, Minion m) {
        super(plugin, viewer, title(plugin, m), 5);
        this.id = m.id();
    }

    private static String title(BambooMinions plugin, Minion m) {
        MinionType t = plugin.catalog().type(m.type());
        return Text.apply(plugin.gui().string(MENU + ".title", "{name} &8[{tier}]"),
                "name", t == null ? m.type() : t.name(), "tier", Roman.of(m.tier()));
    }

    public UUID minionId() {
        return id;
    }

    @Override
    public void onChanged(Minion minion) {
        if (minion == null || minion.id().equals(id)) refresh();
    }

    @Override
    protected void build() {
        Minion m = plugin.registry().get(id);
        MinionType type = m == null ? null : plugin.catalog().type(m.type());
        if (m == null || type == null || !plugin.service().mayManage(viewer, m)) {
            abort(plugin.messages().get("minion.gone"));
            return;
        }
        GuiConfig g = plugin.gui();
        MinionService service = plugin.service();
        MinionsSettings s = plugin.settings();
        fillEmpty(g.filler(MENU, Material.GRAY_STAINED_GLASS_PANE));
        long now = System.currentTimeMillis();
        Tier tier = service.tier(m);
        int capacity = tier.storage(), stored = m.storage().total();

        // ---- info
        List<String> info = new ArrayList<>(Text.applyLines(g.lines(MENU + ".info.lore", List.of(
                        "&7Owner: &f{owner}",
                        "&7A harvest every &f{seconds}{fertilized}",
                        "&7Next harvest in &f{next}",
                        "&7Storage: &f{stored}&7/&f{capacity}",
                        "&7Harvested &f{harvests} &7times",
                        "",
                        "{status}")),
                "owner", m.ownerName(), "seconds", Words.seconds(service.seconds(m)),
                "fertilized", m.fuelBonusAt(now) > 0 ? Text.apply(g.string(MENU + ".info.fertilized", " &d(+{bonus}%)"), "bonus", m.fuelBonusAt(now)) : "",
                "next", service.status(m) == Production.Status.WORKING ? Words.seconds(Math.max(0, (1 - m.progress()) * service.seconds(m))) : "-",
                "stored", Numbers.format(stored), "capacity", Numbers.format(capacity), "harvests", Numbers.format(m.harvests()),
                "status", service.statusText(m)));
        put(INFO, item(head(m, type), Text.apply(g.string(MENU + ".info.name", "{name} &8[&f{tier}&8]"),
                "name", type.name(), "tier", Roman.of(m.tier())), info, false));

        // ---- storage
        int i = 0;
        for (Map.Entry<Material, Integer> e : m.storage().contents().entrySet()) {
            if (i >= STORAGE.length) break;
            Material item = e.getKey();
            int count = e.getValue();
            double price = s.sellEnabled() ? plugin.prices().price(item) : 0;
            List<String> lore = new ArrayList<>();
            lore.add(Text.apply(g.string(MENU + ".storage.count", "&7Stored: &f{count}"), "count", Numbers.format(count)));
            if (price > 0) lore.add(Text.apply(g.string(MENU + ".storage.worth", "&7Worth: &f{money}"), "money", service.money(price * count)));
            lore.add("");
            lore.addAll(g.lines(MENU + ".storage.hint", List.of("&eClick: take a stack", "&eShift-click: take all")));
            ItemStack icon = item(new ItemStack(item, Math.max(1, Math.min(64, count))), "&f" + Words.name(item), lore, false);
            setButton(GuiButton.builder().customItem(icon).slot(STORAGE[i++])
                    .onLeft(ev -> service.collect(viewer, m, item, item.getMaxStackSize()))
                    .onRight(ev -> service.collect(viewer, m, item, item.getMaxStackSize()))
                    .onShiftLeft(ev -> service.collect(viewer, m, item, Integer.MAX_VALUE))
                    .onShiftRight(ev -> service.collect(viewer, m, item, Integer.MAX_VALUE)).build());
        }
        if (m.storage().isEmpty()) {
            put(13, item(Material.CHEST, g.string(MENU + ".storage.empty", "&7Nothing harvested yet"), List.of(), false));
        }

        filterButton(m, type);

        // ---- how full
        double fill = capacity <= 0 ? 1 : Math.min(1, stored / (double) capacity);
        int lit = stored <= 0 ? 0 : Math.max(1, (int) Math.round(fill * BAR.length));
        Material color = fill >= 0.9 ? Material.RED_STAINED_GLASS_PANE : fill >= 0.6 ? Material.YELLOW_STAINED_GLASS_PANE : Material.LIME_STAINED_GLASS_PANE;
        String barName = Text.apply(g.string(MENU + ".bar", "&7Storage: &f{stored}&7/&f{capacity} &8({percent}%)"),
                "stored", Numbers.format(stored), "capacity", Numbers.format(capacity), "percent", Math.round(fill * 100));
        for (int b = 0; b < BAR.length; b++) {
            put(BAR[b], item(b < lit ? color : Material.LIGHT_GRAY_STAINED_GLASS_PANE, barName, List.of(), false));
        }

        // ---- buttons
        setButton(g.template(MENU + ".collect", ItemTemplate.of(COLLECT, Material.HOPPER, "&a&lCollect all",
                        "&7Puts &f{stored} &7items in your inventory."))
                .toBuilder("stored", Numbers.format(stored)).onClick(ev -> service.collect(viewer, m, null, 0)).build());

        if (s.sellEnabled()) {
            double worth = Production.worth(m.storage(), plugin.prices(), 1);
            setButton(g.template(MENU + ".sell", ItemTemplate.of(SELL, Material.GOLD_INGOT, "&6&lSell all",
                            "&7Sells what has a price for &f{money}&7."))
                    .toBuilder("money", service.money(worth)).onClick(ev -> service.sell(viewer, m)).build());
        }

        upgradeButton(m, type, tier);
        fertilizerButton(m, now);

        setButton(g.close(MENU, CLOSE).toBuilder().onClick(ev -> close()).build());
        upgradesButton(m, type);

        fieldButton(m, type);

        if (m.earnings() > 0 || m.has(Upgrade.AUTO_SELL)) {
            setButton(g.template(MENU + ".earnings", ItemTemplate.of(EARNINGS, Material.EMERALD, "&a&lAuto-sell money",
                            "&7Not paid yet: &f{money}", "", "&eClick to take it"))
                    .toBuilder("money", service.money(m.earnings()))
                    .onClick(ev -> {
                        if (service.payEarnings(viewer, List.of(m), "earnings.claimed") <= 0) plugin.messages().send(viewer, "earnings.nothing");
                        refresh();
                    }).build());
        }

        setButton(g.template(MENU + ".pickup", ItemTemplate.of(PICKUP, Material.BARRIER, "&c&lPick up",
                        "&7Gives you the minion back, with", "&7its tier, upgrades and storage."))
                .toBuilder().onClick(ev -> navigate(() -> new ConfirmGui(plugin, viewer,
                        g.string(MENU + ".pickup-confirm.title", "&8Pick up this minion?"),
                        g.lines(MENU + ".pickup-confirm.lore", List.of("&7Its storage goes into your inventory.")),
                        () -> {
                            Minion now2 = plugin.registry().get(id);
                            if (now2 == null || !service.pickUp(viewer, now2)) new MinionMenu(plugin, viewer, m).open();
                        },
                        () -> new MinionMenu(plugin, viewer, m).open()))).build());
    }

    /** How many spots it farms, why others don't count, and the rules of its crop (water, room). */
    private void fieldButton(Minion m, MinionType type) {
        GuiConfig g = plugin.gui();
        MinionsSettings s = plugin.settings();
        MinionService service = plugin.service();
        Growth growth = type.growth();
        int spots = Math.max(0, m.spots()), dry = service.dry(m), cramped = service.cramped(m);
        List<String> problems = new ArrayList<>(), rules = new ArrayList<>();
        if (dry > 0) {
            problems.add(Text.apply(growth == Growth.CANE
                    ? g.string(MENU + ".field.dry-beside", "&c{n} of them miss water right next to them")
                    : g.string(MENU + ".field.dry", "&c{n} of them miss water within 4 blocks"), "n", dry));
        }
        if (cramped > 0) problems.add(Text.apply(g.string(MENU + ".field.no-room", "&c{n} of them have no room to grow"), "n", cramped));
        if (s.needsWater() && growth.wantsWetFarmland() && type.soil().contains(Material.FARMLAND)) {
            rules.add(g.string(MENU + ".field.water", "&7Farmland needs water within 4 blocks:\n&7a water block under its carpet does it."));
        }
        if (s.needsWater() && growth == Growth.CANE) {
            rules.add(g.string(MENU + ".field.water-beside", "&7Sugar cane needs water right next\n&7to the block it grows on."));
        }
        if (growth == Growth.STEM) {
            rules.add(Text.apply(g.string(MENU + ".field.stems", "&7{fruits} grow next to their stems:\n"
                    + "&7rows of stems, with the rows between\n&7left free for the {fruit-lower}s."),
                    "fruits", Words.name(Growth.fruit(type.crop())) + "s", "fruit-lower", cropName(Growth.fruit(type.crop()))));
        }
        if (growth == Growth.CACTUS) {
            rules.add(g.string(MENU + ".field.cactus", "&7Cactus grows on every other spot:\n&7nothing may be right next to it."));
        }
        ItemTemplate field = g.template(MENU + ".field", ItemTemplate.of(FIELD, Material.FARMLAND,
                "&2&lField", "&7Spots it can farm: &f{spots}&7/&f{size}", "{dry}",
                "&7Crops grow on &f{soil} &7that is already", "&7there, with air above, in the {side}×{side}",
                "&7square around it.", "{water}", "&8Fewer spots don't slow it down."));
        if (spots == 0) field = field.withMaterial(Material.COARSE_DIRT); // (templates are cached: no state in the default)
        setButton(field.toBuilder("spots", spots, "size", service.fieldSize(type), "soil", Words.either(type.soil()),
                "side", Field.side(s.radius()), "dry", String.join("\n", problems), "water", String.join("\n", rules)).build());
    }

    private static String cropName(Material m) {
        return Words.name(m).toLowerCase(java.util.Locale.ROOT);
    }

    private void upgradeButton(Minion m, MinionType type, Tier tier) {
        GuiConfig g = plugin.gui();
        if (m.tier() >= plugin.catalog().maxTier()) {
            put(UPGRADE, item(Material.NETHER_STAR, Text.apply(g.string(MENU + ".upgrade.max", "&b&lTier {tier} &7(highest)"),
                    "tier", Roman.of(m.tier())), List.of(), true));
            return;
        }
        Tier next = plugin.catalog().tier(m.tier() + 1);
        setButton(g.template(MENU + ".upgrade", ItemTemplate.of(UPGRADE, Material.EXPERIENCE_BOTTLE, "&b&lUpgrade to tier {next}",
                        "&7A harvest every &f{seconds} &8(now {now})", "&7Storage: &f{storage} &8(now {now-storage})", "",
                        "&7Costs:", "{costs}", "", "&eClick to upgrade"))
                .toBuilder("next", Roman.of(next.level()), "seconds", Words.seconds(type.seconds(next)), "now", Words.seconds(type.seconds(tier)),
                        "storage", Numbers.format(next.storage()), "now-storage", Numbers.format(tier.storage()), "costs", g.costLines(next.cost()))
                .onClick(ev -> {
                    plugin.service().upgrade(viewer, m);
                    refresh();
                }).build());
    }

    private void fertilizerButton(Minion m, long now) {
        GuiConfig g = plugin.gui();
        MinionsSettings s = plugin.settings();
        if (s.fertilizers().isEmpty()) return;
        List<String> kinds = new ArrayList<>();
        for (MinionsSettings.Fertilizer f : s.fertilizerList()) {
            kinds.add(Text.apply(g.string(MENU + ".fertilizer.kind", "&8 • &f{item}&7: +{speed}% for {time}"),
                    "item", Words.name(f.item()), "speed", f.speed(), "time", Words.duration(f.minutes() * 60_000L)));
        }
        int bonus = m.fuelBonusAt(now);
        String state = bonus > 0
                ? Text.apply(g.string(MENU + ".fertilizer.active", "&a+{bonus}% speed, {time} left"), "bonus", bonus, "time", Words.duration(m.fuelUntil() - now))
                : g.string(MENU + ".fertilizer.inactive", "&7None");
        setButton(g.template(MENU + ".fertilizer", ItemTemplate.of(FERTILIZE, Material.BONE_MEAL, "&d&lFertilizer",
                        "&7Now: {state}", "", "&7Faster harvests for a while:", "{kinds}", "",
                        "&eClick: use one from your inventory", "&eShift-click: use all you have", "&8Or right-click the minion holding it."))
                .toBuilder("state", state, "kinds", String.join("\n", kinds)).glow(bonus > 0)
                .onLeft(ev -> {
                    plugin.service().fertilize(viewer, m, false);
                    refresh();
                })
                .onShiftLeft(ev -> {
                    plugin.service().fertilize(viewer, m, true);
                    refresh();
                }).build());
    }

    /** Next to the storage, for a minion that harvests more than one item: what it keeps and what it throws away. */
    private void filterButton(Minion m, MinionType type) {
        List<Material> items = MinionService.filterable(type);
        if (items.size() < 2) return;
        GuiConfig g = plugin.gui();
        if (!plugin.service().filterReady(m)) {
            setButton(g.template(MENU + ".filter-buy", ItemTemplate.of(FILTER, Material.COMPARATOR, "&b&lItem filter &7(not bought)",
                            "&7Choose which items it keeps:", "&7only the wheat, not the seeds.", "", "&7Costs:", "{costs}", "",
                            "&eClick to buy"))
                    .toBuilder("costs", g.costLines(plugin.settings().filterPrice()))
                    .onClick(ev -> {
                        if (plugin.service().buyFilter(viewer, m)) navigate(() -> new FilterMenu(plugin, viewer, m));
                    }).build());
            return;
        }
        List<String> kept = new ArrayList<>(), thrown = new ArrayList<>();
        for (Material item : items) (m.isDiscarded(item) ? thrown : kept).add(Words.name(item));
        String none = g.string(MENU + ".filter.none", "nothing");
        setButton(g.template(MENU + ".filter", ItemTemplate.of(FILTER, Material.COMPARATOR, "&b&lItem filter",
                        "&7Keeps: &a{kept}", "&7Throws away: &c{thrown}", "", "&eClick to choose"))
                .toBuilder("kept", String.join(", ", kept), "thrown", thrown.isEmpty() ? none : String.join(", ", thrown))
                .glow(!thrown.isEmpty())
                .onClick(ev -> navigate(() -> new FilterMenu(plugin, viewer, m))).build());
    }

    /** The upgrades page: each upgrade bought and on, bought and off, or still to buy. */
    private void upgradesButton(Minion m, MinionType type) {
        GuiConfig g = plugin.gui();
        List<String> states = new ArrayList<>();
        for (Upgrade u : Upgrade.values()) {
            if (u == Upgrade.ITEM_FILTER || (u == Upgrade.AUTO_SELL && !plugin.settings().sellEnabled())) continue;
            String key = !plugin.service().useful(type, u) ? "useless" : m.isOn(u) ? "on" : m.has(u) ? "off" : "locked";
            states.add(Text.apply(g.string(MENU + ".upgrades.state-" + key, switch (key) {
                case "on" -> "&a✔ {upgrade}";
                case "off" -> "&7✔ {upgrade} &8(off)";
                case "locked" -> "&e✖ {upgrade} &8(not bought)";
                default -> "&8- {upgrade} (nothing to do here)";
            }), "upgrade", UpgradesMenu.name(plugin, u)));
        }
        setButton(g.template(MENU + ".upgrades", ItemTemplate.of(UPGRADES, Material.ANVIL, "&e&lUpgrades",
                        "{states}", "", "&eClick to see them"))
                .toBuilder("states", String.join("\n", states))
                .onClick(ev -> navigate(() -> new UpgradesMenu(plugin, viewer, m))).build());
    }

    /** Redraws every open menu of this minion (after a harvest, a sale, an upgrade...). */
    public static void refreshAll(Minion m) {
        for (MinionsGui gui : BambooCore.get().guis().openOfType(MinionsGui.class)) gui.onChanged(m);
    }
}
