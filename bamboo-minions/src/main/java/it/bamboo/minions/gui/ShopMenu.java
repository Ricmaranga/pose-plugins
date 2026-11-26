package it.bamboo.minions.gui;

import it.bamboo.core.BambooCore;
import it.bamboo.core.economy.Transactions;
import it.bamboo.core.gui.ConfirmGui;
import it.bamboo.core.gui.GuiButton;
import it.bamboo.core.gui.GuiConfig;
import it.bamboo.core.gui.ItemTemplate;
import it.bamboo.core.text.Text;
import it.bamboo.core.util.Players;
import it.bamboo.minions.BambooMinions;
import it.bamboo.minions.Words;
import it.bamboo.minions.model.Drop;
import it.bamboo.minions.model.Field;
import it.bamboo.minions.model.MinionType;
import it.bamboo.minions.model.Tier;
import it.bamboo.minions.service.MinionItems;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** {@code /minions shop}: every minion type with a {@code price}, as a tier I minion. */
public final class ShopMenu extends MinionsGui {

    public static final String MENU = "shop";
    private static final int[] SLOTS = {10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25, 28, 29, 30, 31, 32, 33, 34};

    public ShopMenu(BambooMinions plugin, Player viewer) {
        super(plugin, viewer, plugin.gui().string(MENU + ".title", "&8Minion shop"), rows(plugin));
    }

    @Override
    public void onChanged(it.bamboo.minions.model.Minion minion) {
        // nothing in the shop depends on placed minions
    }

    private static int rows(BambooMinions plugin) {
        int n = 0;
        for (MinionType t : plugin.catalog().types()) if (t.price() != null) n++;
        return Math.min(6, 3 + (Math.max(1, Math.min(n, SLOTS.length)) + 6) / 7);
    }

    @Override
    protected void build() {
        GuiConfig g = plugin.gui();
        fillEmpty(g.filler(MENU, Material.BLACK_STAINED_GLASS_PANE));
        Tier first = plugin.catalog().tier(1);
        int side = Field.side(plugin.settings().radius()), i = 0;
        for (MinionType type : plugin.catalog().types()) {
            if (type.price() == null || i >= SLOTS.length) continue;
            List<String> drops = new ArrayList<>();
            for (Drop d : type.drops()) {
                String amount = d.min() == d.max() ? Integer.toString(d.min()) : d.min() + "-" + d.max();
                String chance = d.chance() < 1 ? " &8(" + Math.round(d.chance() * 1000) / 10.0 + "%)" : "";
                drops.add(Text.apply(g.string(MENU + ".drop", "&8 • &f{amount} {item}{chance}"),
                        "amount", amount, "item", Words.name(d.item()), "chance", chance));
            }
            List<String> lore = Text.applyLines(g.lines(MENU + ".type.lore", List.of(
                            "&7Farms {crop} on a {side}×{side} field",
                            "&7of {soil}.",
                            "",
                            "&7Each harvest gives:",
                            "{drops}",
                            "&7Tier I: a harvest every &f{seconds}",
                            "",
                            "&7Price:",
                            "{costs}",
                            "",
                            "&eClick to buy")),
                    "crop", Words.name(type.crop()).toLowerCase(), "side", side, "soil", Words.either(type.soil()),
                    "drops", String.join("\n", drops), "seconds", Words.seconds(type.seconds(first)),
                    "costs", g.costLines(type.price()));
            ItemStack icon = item(type.icon(), type.name(), lore, false);
            setButton(GuiButton.builder().customItem(icon).slot(SLOTS[i++]).onClick(e -> confirm(type)).build());
        }
        setButton(g.template(MENU + ".back", ItemTemplate.of(inventory.getSize() - 9, Material.ARROW, "&c← Your minions"))
                .withSlot(inventory.getSize() - 9).toBuilder()
                .onClick(e -> navigate(() -> new MyMinionsMenu(plugin, viewer, viewer.getUniqueId(), viewer.getName()))).build());
    }

    private void confirm(MinionType type) {
        GuiConfig g = plugin.gui();
        List<String> lore = new ArrayList<>(Text.applyLines(g.lines(MENU + ".confirm.lore", List.of("&7Price:", "{costs}")),
                "costs", g.costLines(type.price())));
        navigate(() -> new ConfirmGui(plugin, viewer, Text.apply(g.string(MENU + ".confirm.title", "&8Buy a {name}&8?"), "name", type.name()),
                lore, () -> buy(type), () -> new ShopMenu(plugin, viewer).open()));
    }

    private void buy(MinionType type) {
        if (!viewer.hasPermission(BambooMinions.SHOP)) return;
        ItemStack item = plugin.items().create(type, MinionItems.Info.fresh(type.id(), 1), viewer);
        Transactions.Result r = Transactions.purchase(viewer, type.price(), BambooCore.get().currencies(), () -> {
            int dropped = Players.giveOrDrop(viewer, item, 1);
            if (dropped > 0) plugin.messages().send(viewer, "shop.dropped");
            return true;
        });
        if (!r.ok()) {
            Transactions.notify(viewer, r, BambooCore.get().currencies());
            plugin.settings().sounds().error().play(viewer);
            return;
        }
        plugin.settings().sounds().upgrade().play(viewer);
        plugin.messages().send(viewer, "shop.bought", "name", type.name(), "soil", Words.either(type.soil()),
                "side", Field.side(plugin.settings().radius()));
        new ShopMenu(plugin, viewer).open();
    }
}
