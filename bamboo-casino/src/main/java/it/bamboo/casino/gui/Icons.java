package it.bamboo.casino.gui;

import it.bamboo.casino.BambooCasino;
import it.bamboo.casino.engine.cards.Card;
import it.bamboo.core.gui.GuiConfig;
import it.bamboo.core.gui.ItemTemplate;
import it.bamboo.core.item.ItemBuilder;
import it.bamboo.core.item.Skulls;
import it.bamboo.core.text.Text;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.Locale;

/** Items the menus draw: material specs from the configs, playing cards, panes. */
public final class Icons {

    private Icons() {
    }

    /** A material name or {@code head-<base64>}; {@code def} when it isn't a valid item. */
    public static ItemStack of(String spec, Material def) {
        if (spec != null && spec.regionMatches(true, 0, "head-", 0, 5)) return Skulls.fromBase64(spec.substring(5));
        Material m = spec == null ? null : Material.matchMaterial(spec.trim());
        return new ItemStack(m != null && m.isItem() ? m : def);
    }

    public static ItemStack named(ItemStack base, String name, List<String> lore, int amount, boolean glow, int customModelData) {
        ItemBuilder b = ItemBuilder.of(base).name(name).hideExtras().amount(Math.max(1, amount)).glow(glow);
        if (lore != null && !lore.isEmpty()) b.lore(lore);
        if (customModelData != 0) b.customModelData(customModelData);
        return b.build();
    }

    public static ItemStack named(ItemStack base, String name, List<String> lore) {
        return named(base, name, lore, 1, false, 0);
    }

    /** A plain pane (or any item) with a blank name: background, frames, lamps. */
    public static ItemStack pane(Material m) {
        if (m == null || m.isAir()) return null;
        return ItemBuilder.of(m).name(" ").hideExtras().build();
    }

    public static ItemStack pane(Material m, String name) {
        if (m == null || m.isAir()) return null;
        return ItemBuilder.of(m).name(name).hideExtras().build();
    }

    public static ItemStack glow(ItemStack item, boolean glow) {
        if (item == null) return null;
        return ItemBuilder.of(item).glow(glow).build();
    }

    /** The "← Casino" arrow back to the lobby ({@code bet-bar.back}), under every game and list. */
    public static ItemTemplate lobbyBack(GuiConfig g) {
        return g.template("bet-bar.back", ItemTemplate.of(0, Material.ARROW, "&c← Casino", "&7Back to the casino lobby"));
    }

    /** Template item with placeholders, without click handlers. */
    public static ItemStack template(ItemTemplate t, Object... placeholders) {
        return t.toBuilder(placeholders).build().getItemStack();
    }

    // ------------------------------------------------------------------ cards

    /**
     * A face-up card. Material per suit and name from gui.yml ({@code cards.*}); with
     * {@code cards.custom-model-data-start > 0} every card gets its own model id (start + 0..51) for resource packs.
     */
    public static ItemStack card(BambooCasino plugin, Card card) {
        GuiConfig g = plugin.gui();
        String suit = card.suit().name().toLowerCase(Locale.ROOT);
        Material m = g.material("cards.materials." + suit, Material.PAPER);
        String color = card.suit().red() ? g.string("cards.red-color", "&c") : g.string("cards.black-color", "&f");
        String name = Text.apply(g.string("cards.name", "{color}&l{rank}{suit}"), "color", color,
                "rank", card.rank().label(), "suit", String.valueOf(card.suit().symbol()));
        // The stack shows what the card counts: 2-10 their number, J Q K 10, an ace 1.
        int amount = card.rank().value();
        int start = g.number("cards.custom-model-data-start", 0);
        return named(new ItemStack(m), name, List.of(), amount, false, start > 0 ? start + card.index() : 0);
    }

    public static ItemStack cardBack(BambooCasino plugin) {
        return back(plugin, List.of(), false);
    }

    /** A face-down card the player turns over by clicking it: it glows, with {@code cards.turn-lore}. */
    public static ItemStack cardToTurn(BambooCasino plugin) {
        return back(plugin, plugin.gui().lines("cards.turn-lore", List.of("&eClick to turn it over")), true);
    }

    private static ItemStack back(BambooCasino plugin, List<String> lore, boolean glow) {
        GuiConfig g = plugin.gui();
        int start = g.number("cards.custom-model-data-start", 0);
        return named(new ItemStack(g.material("cards.back", Material.BLUE_TERRACOTTA)), g.string("cards.back-name", "&9&l?"),
                lore, 1, glow, start > 0 ? start + 52 : 0);
    }
}
