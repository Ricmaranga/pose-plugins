package it.bamboo.spawners.gui;

import it.bamboo.core.BambooCore;
import it.bamboo.core.economy.Price;
import it.bamboo.core.gui.GuiButton;
import it.bamboo.core.gui.ItemTemplate;
import it.bamboo.core.gui.BambooGui;
import it.bamboo.core.text.Text;
import it.bamboo.spawners.BambooSpawners;
import it.bamboo.spawners.model.BulkDiscounts;
import it.bamboo.spawners.model.ShopEntry;
import it.bamboo.spawners.service.ShopService;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

/**
 * Quantity selector and confirmation. The entry is looked up again on every build and purchase, so an admin
 * disabling or repricing it while the menu is open takes effect immediately.
 */
public final class ShopPurchaseMenu extends BambooGui<BambooSpawners> {

    private static final String MENU = "shop-purchase";
    private final String entryId;
    private final int returnPage;
    private int quantity;

    public ShopPurchaseMenu(BambooSpawners plugin, Player viewer, String entryId, int quantity, int returnPage) {
        super(plugin, viewer, plugin.guiConfig().title(MENU, "&8Buy spawners"), 3);
        this.entryId = entryId;
        this.quantity = Math.max(1, quantity);
        this.returnPage = returnPage;
    }

    @Override
    protected void build() {
        ShopEntry entry = plugin.shop().entry(entryId);
        if (entry == null || !entry.rule().enabled()) {
            abort(plugin.messages().get("shop.entry-unavailable"));
            return;
        }
        int maxQty = plugin.settings().maxPurchase;
        quantity = Math.clamp(quantity, 1, maxQty);
        int max = plugin.upgrades().track(entry.type()).maxLevel();
        BulkDiscounts discounts = plugin.shop().discountsFor(entry);
        BulkDiscounts.Tier tier = discounts.forQuantity(quantity);
        Price full = entry.rule().price().multiply(quantity);
        Price total = entry.rule().price().multiply(quantity * discounts.factor(quantity));
        Ph ph = Ph.of()
                .put("type", plugin.names().entity(entry.type()))
                .put("level", Math.min(entry.level(), max))
                .put("amount", quantity)
                .put("costs", costsWithDiscount(total, full, discounts, tier))
                .put("full_costs", plugin.feedback().costLines(full))
                .put("discount", tier == null ? "0" : BulkDiscounts.percentText(tier.percent()))
                .put("unit_costs", plugin.feedback().costLines(entry.rule().price()));

        ItemTemplate preview = plugin.guiConfig().template(MENU + ".preview", ItemTemplate.of(13, Material.SPAWNER, "&e{amount}x {type} Spawner"));
        // The builder applies its own amount over the custom item's, so the stack size must be set here too.
        int shown = Math.min(64, quantity);
        setButton(preview.toBuilder(ph.array())
                .customItem(plugin.items().create(entry.type(), entry.level(), shown))
                .amount(shown)
                .build());

        List<Integer> steps = plugin.settings().quantitySteps;
        int[] minusSlots = {11, 10, 9};
        int[] plusSlots = {15, 16, 17};
        for (int i = 0; i < steps.size() && i < 3; i++) {
            int step = steps.get(i);
            setButton(GuiButton.builder().material(Material.RED_STAINED_GLASS_PANE).name("&c-" + step).amount(Math.min(64, step))
                    .slot(minusSlots[i]).onClick(e -> {
                        quantity = Math.max(1, quantity - step);
                        refresh();
                    }).build());
            setButton(GuiButton.builder().material(Material.LIME_STAINED_GLASS_PANE).name("&a+" + step).amount(Math.min(64, step))
                    .slot(plusSlots[i]).onClick(e -> {
                        quantity = Math.min(maxQty, quantity + step);
                        refresh();
                    }).build());
        }

        ItemTemplate confirm = plugin.guiConfig().template(MENU + ".confirm", ItemTemplate.of(22, Material.EMERALD_BLOCK, "&aBuy {amount}x"));
        setButton(confirm.toBuilder(ph.array()).onLeft(e -> {
            ShopEntry fresh = plugin.shop().entry(entryId);
            if (fresh == null || !fresh.rule().enabled()) {
                close();
                plugin.messages().send(viewer, "shop.entry-unavailable");
                return;
            }
            ShopService.Result r = plugin.shopService().buy(viewer, fresh, quantity);
            if (r == ShopService.Result.OK) close();
            else refresh();
        }).build());

        ItemTemplate back = plugin.guiConfig().template(MENU + ".back", ItemTemplate.of(18, Material.ARROW, "&c← Back"));
        String category = entry.category();
        setButton(back.toBuilder().onClick(e -> navigate(() -> new ShopCategoryMenu(plugin, viewer, category, returnPage))).build());

        Material filler = plugin.guiConfig().filler(MENU, Material.GRAY_STAINED_GLASS_PANE);
        if (!filler.isAir()) fillEmpty(GuiButton.filler(0, filler));
    }

    /**
     * The total's cost lines, then the discount reached and the next one, so menus from older gui.yml files
     * (whose lore only has {costs}) show discounts too. Set discount-line / next-discount-line to "" to hide them.
     */
    private String costsWithDiscount(Price total, Price full, BulkDiscounts discounts, BulkDiscounts.Tier tier) {
        StringBuilder sb = new StringBuilder(plugin.feedback().costLines(total));
        if (full.isFree()) return sb.toString();
        if (tier != null) {
            List<String> was = new ArrayList<>();
            for (String part : full.describe(BambooCore.get().currencies())) was.add(Text.strip(part));
            String line = Text.apply(plugin.guiConfig().string(MENU + ".discount-line", "&a✔ Bulk discount: &f-{percent}% &8(was &m{was}&8)"),
                    "percent", BulkDiscounts.percentText(tier.percent()), "min", tier.min(), "was", String.join(", ", was));
            if (!line.isEmpty()) sb.append('\n').append(line);
        }
        BulkDiscounts.Tier next = discounts.next(quantity);
        if (next != null && next.min() <= plugin.settings().maxPurchase) {
            String line = Text.apply(plugin.guiConfig().string(MENU + ".next-discount-line", "&7Buy &f{min}+ &7to get &a-{percent}%"),
                    "percent", BulkDiscounts.percentText(next.percent()), "min", next.min());
            if (!line.isEmpty()) sb.append('\n').append(line);
        }
        return sb.toString();
    }
}
