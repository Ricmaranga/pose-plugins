package it.bamboo.minions.gui;

import it.bamboo.core.gui.GuiConfig;
import it.bamboo.core.gui.ItemTemplate;
import it.bamboo.core.text.Text;
import it.bamboo.minions.BambooMinions;
import it.bamboo.minions.MinionsSettings;
import it.bamboo.minions.Roman;
import it.bamboo.minions.Words;
import it.bamboo.minions.model.Minion;
import it.bamboo.minions.model.MinionType;
import it.bamboo.minions.model.Recipes;
import it.bamboo.minions.model.Upgrade;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * A minion's upgrades: auto-sell, auto-smelt and auto-block. Each is bought once for this minion, then switched on
 * and off for free. One that does nothing for this crop (auto-smelt on wheat) says so and can't be bought.
 * <pre>
 *  ·  ·  ·  ·  ·  ·  ·  ·  ·
 *  ·  · sell · smelt · block ·  ·
 *  back ·  ·  ·  ·  ·  ·  ·  ·
 * </pre>
 */
public final class UpgradesMenu extends MinionsGui {

    public static final String MENU = "upgrades";
    private static final int BACK = 18;

    private final UUID id;

    public UpgradesMenu(BambooMinions plugin, Player viewer, Minion m) {
        super(plugin, viewer, title(plugin, m), 3);
        this.id = m.id();
    }

    private static String title(BambooMinions plugin, Minion m) {
        MinionType t = plugin.catalog().type(m.type());
        return Text.apply(plugin.gui().string(MENU + ".title", "{name} &8» Upgrades"),
                "name", t == null ? m.type() : t.name(), "tier", Roman.of(m.tier()));
    }

    /** "Auto-sell", "Auto-smelt", "Auto-block" (gui.yml {@code upgrades.names}). */
    public static String name(BambooMinions plugin, Upgrade u) {
        return plugin.gui().string(MENU + ".names." + u.id(), switch (u) {
            case AUTO_SELL -> "Auto-sell";
            case AUTO_SMELT -> "Auto-smelt";
            case AUTO_BLOCK -> "Auto-block";
            case ITEM_FILTER -> "Item filter";
        });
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
        fillEmpty(g.filler(MENU, Material.GRAY_STAINED_GLASS_PANE));
        for (Upgrade u : Upgrade.values()) {
            if (u == Upgrade.ITEM_FILTER || (u == Upgrade.AUTO_SELL && !plugin.settings().sellEnabled())) continue;
            button(m, type, u);
        }
        setButton(g.back(MENU, BACK).toBuilder().onClick(e -> navigate(() -> new MinionMenu(plugin, viewer, m))).build());
    }

    private void button(Minion m, MinionType type, Upgrade u) {
        GuiConfig g = plugin.gui();
        MinionsSettings s = plugin.settings();
        String path = MENU + "." + u.id(), name = name(plugin, u);
        int slot = switch (u) {
            case AUTO_SELL -> 11;
            case AUTO_SMELT -> 13;
            case AUTO_BLOCK -> 15;
            case ITEM_FILTER -> 22;
        };
        Material icon = switch (u) {
            case AUTO_SELL -> Material.HOPPER;
            case AUTO_SMELT -> Material.FURNACE;
            case AUTO_BLOCK -> Material.CRAFTING_TABLE;
            case ITEM_FILTER -> Material.COMPARATOR;
        };
        if (!plugin.service().useful(type, u)) {
            put(g.number(path + ".slot", slot), item(Material.GRAY_DYE, Text.apply(g.string(MENU + ".useless-name", "&8&l{name}"), "name", name),
                    Text.applyLines(g.lines(path + ".useless", List.of(u == Upgrade.AUTO_SMELT
                            ? "&7Nothing this minion harvests\n&7can be smelted."
                            : "&7Nothing this minion harvests\n&7can be packed into blocks.")), "name", name), false));
            return;
        }
        String state = m.isOn(u) ? "on" : m.has(u) ? "off" : "locked";
        ItemTemplate t = g.template(path + "." + state, ItemTemplate.of(slot, icon, switch (state) {
            case "on" -> "&a&l{name}: on";
            case "off" -> "&7&l{name}: off";
            default -> "&e&l{name} &7(not bought)";
        }, state.equals("locked")
                ? new String[]{"{what}", "", "&7Costs:", "{costs}", "", "&eClick to buy"}
                : new String[]{"{what}", "", state.equals("on") ? "&eClick to turn it off" : "&eClick to turn it on"}));
        setButton(t.toBuilder("name", name, "what", String.join("\n", what(m, type, u)), "costs", g.costLines(s.upgradePrice(u)),
                        "rate", Math.round(s.autoSellRate() * 100))
                .glow(m.isOn(u))
                .onClick(e -> plugin.service().upgrade(viewer, m, u)).build());
    }

    /** What the upgrade does for this minion, as lore lines. */
    private List<String> what(Minion m, MinionType type, Upgrade u) {
        GuiConfig g = plugin.gui();
        Recipes r = plugin.settings().recipes();
        List<String> out = new ArrayList<>();
        switch (u) {
            case AUTO_SELL -> out.addAll(Text.applyLines(g.lines(MENU + ".auto-sell.what", List.of(
                            "&7Sells the storage by itself every", "&7time it fills up, at &f{rate}% &7of the price.",
                            "&7The money is paid to you.")),
                    "rate", Math.round(plugin.settings().autoSellRate() * 100)));
            case AUTO_SMELT -> {
                out.addAll(g.lines(MENU + ".auto-smelt.what", List.of("&7What it harvests comes out", "&7of a furnace:")));
                for (Material[] pair : r.smeltsFor(type.drops())) {
                    out.add(Text.apply(g.string(MENU + ".auto-smelt.line", "&8 • &f{from} &7→ &f{to}"),
                            "from", Words.name(pair[0]), "to", Words.name(pair[1])));
                }
            }
            case AUTO_BLOCK -> {
                out.addAll(g.lines(MENU + ".auto-block.what", List.of("&7Packs its harvest into blocks:", "&7its storage lasts much longer.")));
                Map<Material, Recipes.Compact> packs = new LinkedHashMap<>(r.blocksFor(type.drops(), false));
                packs.putAll(r.blocksFor(type.drops(), true));
                for (Map.Entry<Material, Recipes.Compact> e : packs.entrySet()) {
                    out.add(Text.apply(g.string(MENU + ".auto-block.line", "&8 • &f{amount} {item} &7→ &f{block}"),
                            "amount", e.getValue().amount(), "item", Words.name(e.getKey()), "block", Words.name(e.getValue().block())));
                }
            }
        }
        return out;
    }
}
