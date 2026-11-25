package it.bamboo.polls.gui;

import it.bamboo.core.gui.BambooGui;
import it.bamboo.core.gui.GuiConfig;
import it.bamboo.core.item.ItemBuilder;
import it.bamboo.core.item.Skulls;
import it.bamboo.core.text.Text;
import it.bamboo.polls.BambooPolls;
import it.bamboo.polls.TextWrap;
import it.bamboo.polls.TimeText;
import it.bamboo.polls.poll.Poll;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;

/** Base of the poll menus: they redraw when a poll they show changes, and share how options and polls look. */
public abstract class PollsMenu extends BambooGui<BambooPolls> {

    /** One colour per option, in turn (gui.yml {@code option-colors}). */
    private static final List<String> COLORS = List.of("LIME", "LIGHT_BLUE", "YELLOW", "MAGENTA", "ORANGE", "CYAN",
            "PINK", "RED", "PURPLE", "WHITE", "GREEN", "BLUE", "BROWN");

    protected PollsMenu(BambooPolls plugin, Player viewer, String title, int rows) {
        super(plugin, viewer, title, rows);
    }

    /** Called when {@code poll} changed (null = the time moved on); redraws by default. */
    public void onChanged(Poll poll) {
        refresh();
    }

    protected void put(int slot, ItemStack item) {
        if (slot < 0 || slot >= inventory.getSize()) return;
        buttons.remove(slot);
        inventory.setItem(slot, item);
    }

    protected boolean admin() {
        return viewer.hasPermission(BambooPolls.ADMIN_PERMISSION);
    }

    protected static ItemStack item(ItemStack base, String name, List<String> lore, boolean glow) {
        ItemBuilder b = ItemBuilder.of(base).name(name).hideExtras().glow(glow);
        if (lore != null && !lore.isEmpty()) b.lore(lore);
        return b.build();
    }

    protected static ItemStack item(Material m, String name, List<String> lore, boolean glow) {
        return item(new ItemStack(m), name, lore, glow);
    }

    // ------------------------------------------------------------------ how polls look

    /** The colour word of option {@code index}, e.g. "LIME" (gui.yml {@code option-colors}). */
    protected String color(int index) {
        List<String> colors = plugin.gui().lines("option-colors", COLORS);
        if (colors.isEmpty()) colors = COLORS;
        return colors.get(Math.floorMod(index, colors.size())).trim().toUpperCase(java.util.Locale.ROOT);
    }

    protected Material colored(int index, String kind, Material def) {
        Material m = Material.matchMaterial(color(index) + "_" + kind);
        return m != null && m.isItem() ? m : def;
    }

    /** The option's icon: its own (a material or head-&lt;base64&gt;) or a block in the option's colour. */
    protected ItemStack optionIcon(Poll p, int index) {
        String spec = p.options().get(index).icon();
        if (spec != null && spec.regionMatches(true, 0, "head-", 0, 5)) return Skulls.fromBase64(spec.substring(5));
        Material m = spec == null || spec.isBlank() ? null : Material.matchMaterial(spec.trim());
        if (m != null && m.isItem() && !m.isAir()) return new ItemStack(m);
        return new ItemStack(colored(index, "WOOL", Material.WHITE_WOOL));
    }

    /** The question over a few tooltip lines. */
    protected List<String> question(Poll p) {
        GuiConfig g = plugin.gui();
        return TextWrap.wrap(p.question(), Math.max(10, g.number("question-width", 32)), g.string("question-style", "&f"));
    }

    /** "&a● Open · ends in 3h 12m", "&7Ended 2d ago", "&8Draft". */
    protected String status(Poll p) {
        GuiConfig g = plugin.gui();
        long now = System.currentTimeMillis();
        return switch (p.status()) {
            case DRAFT -> g.string("status.draft", "&8✎ Draft: only admins see it");
            case OPEN -> p.ends() > 0
                    ? Text.apply(g.string("status.open", "&a● Open &7· ends in &f{left}"), "left", TimeText.format(p.timeLeft(now)))
                    : g.string("status.open-no-end", "&a● Open &7· until an admin ends it");
            case ENDED -> Text.apply(g.string("status.ended", "&7Ended &f{ago} &7ago"), "ago", TimeText.format(now - p.ended()));
        };
    }

    /** The menu title for a poll: its question, shortened. */
    protected static String shortQuestion(Poll p, int max) {
        String plain = Text.strip(Text.color(p.question()));
        return plain.length() <= max ? plain : plain.substring(0, Math.max(1, max - 1)).trim() + "…";
    }
}
