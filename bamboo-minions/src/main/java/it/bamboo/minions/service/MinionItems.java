package it.bamboo.minions.service;

import it.bamboo.core.gui.GuiConfig;
import it.bamboo.core.item.ItemBuilder;
import it.bamboo.core.item.Skulls;
import it.bamboo.core.text.Text;
import it.bamboo.minions.BambooMinions;
import it.bamboo.minions.Roman;
import it.bamboo.minions.Words;
import it.bamboo.minions.model.Field;
import it.bamboo.minions.model.Growth;
import it.bamboo.minions.model.Minion;
import it.bamboo.minions.model.MinionType;
import it.bamboo.minions.model.Tier;
import it.bamboo.minions.model.Upgrade;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.OfflinePlayer;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * The item that places a minion: a head (placing a block goes through every protection plugin) that carries the type,
 * the tier and what the minion keeps when it is picked up again.
 */
public final class MinionItems {

    /**
     * What a minion item carries. {@code upgrades}: bought ones; {@code fuelMs}: fertilizer time left when picked up;
     * {@code discarded}: what its item filter throws away.
     */
    public record Info(String type, int tier, Set<Upgrade> upgrades, int fuelBonus, long fuelMs, long harvests,
                       Set<Material> discarded) {

        public Info {
            upgrades = upgrades == null || upgrades.isEmpty() ? EnumSet.noneOf(Upgrade.class) : EnumSet.copyOf(upgrades);
            discarded = discarded == null || discarded.isEmpty() ? EnumSet.noneOf(Material.class) : EnumSet.copyOf(discarded);
        }

        public static Info fresh(String type, int tier) {
            return new Info(type, tier, Set.of(), 0, 0, 0, Set.of());
        }
    }

    private final BambooMinions plugin;
    private final NamespacedKey typeKey, tierKey, upgradesKey, autoSellKey, fuelBonusKey, fuelMsKey, harvestsKey, discardedKey;

    public MinionItems(BambooMinions plugin) {
        this.plugin = plugin;
        this.typeKey = new NamespacedKey(plugin, "minion-type");
        this.tierKey = new NamespacedKey(plugin, "minion-tier");
        this.upgradesKey = new NamespacedKey(plugin, "minion-upgrades");
        this.autoSellKey = new NamespacedKey(plugin, "minion-auto-sell"); // items from before minion-upgrades
        this.fuelBonusKey = new NamespacedKey(plugin, "minion-fuel-bonus");
        this.fuelMsKey = new NamespacedKey(plugin, "minion-fuel-ms");
        this.harvestsKey = new NamespacedKey(plugin, "minion-harvests");
        this.discardedKey = new NamespacedKey(plugin, "minion-discarded");
    }

    /** @param skin whose face the item shows when the type has no head texture of its own (null = the default head) */
    public ItemStack create(MinionType type, Info info, OfflinePlayer skin) {
        GuiConfig g = plugin.gui();
        Tier tier = plugin.catalog().tier(info.tier());
        int side = Field.side(plugin.settings().radius());
        List<String> extras = new ArrayList<>();
        for (Upgrade u : info.upgrades()) {
            extras.add(g.string("item." + u.id(), switch (u) {
                case AUTO_SELL -> "&a✔ Auto-sell";
                case AUTO_SMELT -> "&a✔ Auto-smelt";
                case AUTO_BLOCK -> "&a✔ Auto-block";
                case ITEM_FILTER -> "&a✔ Item filter";
            }));
        }
        if (info.fuelMs() > 0 && info.fuelBonus() > 0) {
            extras.add(Text.apply(g.string("item.fertilizer", "&a✔ Fertilizer: +{bonus}% for {time}"),
                    "bonus", info.fuelBonus(), "time", Words.duration(info.fuelMs())));
        }
        if (info.harvests() > 0) {
            extras.add(Text.apply(g.string("item.harvests", "&7Harvested &f{n} &7times"), "n", String.format("%,d", info.harvests())));
        }
        Object[] ph = {"name", type.name(), "tier", Roman.of(tier.level()), "crop", Words.name(type.crop()).toLowerCase(),
                "side", side, "seconds", Words.seconds(type.seconds(tier)), "storage", String.format("%,d", tier.storage()),
                "soil", Words.either(type.soil()), "extras", String.join("\n", extras),
                "tip", tip(type)};
        List<String> lore = new ArrayList<>();
        for (String line : Text.applyLines(g.lines("item.lore", List.of(
                "&7Farms {crop} on the {side}×{side} field around it.",
                "",
                "&7Tier &f{tier}&7: a harvest every &f{seconds}",
                "&7Storage: &f{storage} &7items",
                "{extras}",
                "",
                "&ePlace it in the middle of {soil}.",
                "{tip}")), ph)) {
            if (!line.isEmpty() || (!lore.isEmpty() && !lore.get(lore.size() - 1).isEmpty())) lore.add(line); // no double gaps
        }
        while (!lore.isEmpty() && lore.get(lore.size() - 1).isEmpty()) lore.remove(lore.size() - 1);

        ItemBuilder b = ItemBuilder.of(base(type, skin))
                .name(Text.apply(g.string("item.name", "{name} &8[&f{tier}&8]"), ph))
                .lore(lore)
                .hideExtras();
        return b.meta(meta -> write(meta.getPersistentDataContainer(), info)).build();
    }

    /** {@code {tip}}: how to keep its field watered, for the crops that need water. */
    private String tip(MinionType type) {
        GuiConfig g = plugin.gui();
        if (type.growth() == Growth.CANE) return g.string("item.tip-cane", "&8Sugar cane needs water right next to it.");
        return type.growth().wantsWetFarmland() && type.soil().contains(Material.FARMLAND)
                ? g.string("item.tip", "&8Best on a carpet over water: the water keeps the farmland wet.") : "";
    }

    private static ItemStack base(MinionType type, OfflinePlayer skin) {
        String head = type.head();
        if (head.length() > 40) return Skulls.fromBase64(head);
        ItemBuilder b = ItemBuilder.of(Material.PLAYER_HEAD);
        if (skin != null) b.skullOwner(skin);
        return b.build();
    }

    private void write(PersistentDataContainer pdc, Info info) {
        pdc.set(typeKey, PersistentDataType.STRING, info.type());
        pdc.set(tierKey, PersistentDataType.INTEGER, info.tier());
        if (!info.upgrades().isEmpty()) {
            StringBuilder ids = new StringBuilder();
            for (Upgrade u : info.upgrades()) ids.append(ids.isEmpty() ? "" : ",").append(u.id());
            pdc.set(upgradesKey, PersistentDataType.STRING, ids.toString());
        }
        if (info.fuelMs() > 0 && info.fuelBonus() > 0) {
            pdc.set(fuelBonusKey, PersistentDataType.INTEGER, info.fuelBonus());
            pdc.set(fuelMsKey, PersistentDataType.LONG, info.fuelMs());
        }
        if (info.harvests() > 0) pdc.set(harvestsKey, PersistentDataType.LONG, info.harvests());
        if (!info.discarded().isEmpty()) pdc.set(discardedKey, PersistentDataType.STRING, Minion.encodeItems(info.discarded()));
    }

    /** @return what the item carries, or null if it isn't a minion item */
    public Info read(ItemStack item) {
        if (item == null || item.getType() != Material.PLAYER_HEAD || !item.hasItemMeta()) return null;
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return null;
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        String type = pdc.get(typeKey, PersistentDataType.STRING);
        if (type == null) return null;
        Integer tier = pdc.get(tierKey, PersistentDataType.INTEGER);
        Integer bonus = pdc.get(fuelBonusKey, PersistentDataType.INTEGER);
        Long fuel = pdc.get(fuelMsKey, PersistentDataType.LONG), harvests = pdc.get(harvestsKey, PersistentDataType.LONG);
        Set<Upgrade> upgrades = Upgrade.parseList(pdc.get(upgradesKey, PersistentDataType.STRING));
        if (pdc.has(autoSellKey, PersistentDataType.BYTE)) upgrades.add(Upgrade.AUTO_SELL);
        return new Info(type, tier == null ? 1 : Math.max(1, tier), upgrades,
                bonus == null ? 0 : bonus, fuel == null ? 0 : fuel, harvests == null ? 0 : harvests,
                Minion.decodeItems(pdc.get(discardedKey, PersistentDataType.STRING)));
    }
}
