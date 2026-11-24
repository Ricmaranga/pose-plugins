package it.bamboo.casino.gui.game;

import it.bamboo.casino.BambooCasino;
import it.bamboo.casino.engine.wheel.WheelLayout;
import it.bamboo.casino.gui.Icons;
import it.bamboo.core.gui.GuiConfig;
import it.bamboo.core.util.Numbers;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.BiConsumer;

/** Drawing shared by the wheel screens (solo, live) and the bet screen: the ring of cells, odds and last results. */
public final class WheelArt {

    public static final String MENU = "wheel-menu";
    /** The ring around a 6-row menu, clockwise from the top-left corner. */
    public static final int[] RING = {0, 1, 2, 3, 4, 5, 6, 7, 8, 17, 26, 35, 44, 53, 52, 51, 50, 49, 48, 47, 46, 45, 36, 27, 18, 9};

    private WheelArt() {
    }

    public static String pays(WheelLayout.Segment s) {
        return s.multiplier() <= 0 ? "-" : Numbers.format(s.multiplier()) + "x";
    }

    /** One cell of the ring; the lit cell is the light running around. */
    public static ItemStack cell(BambooCasino plugin, WheelLayout.Segment s, boolean lit) {
        if (lit) {
            return Icons.named(new ItemStack(plugin.gui().material(MENU + ".light", Material.SEA_LANTERN)), s.name(), List.of(), 1, true, 0);
        }
        return Icons.named(Icons.of(s.material(), Material.WHITE_CONCRETE), s.name(), List.of("&7Pays: &f" + pays(s)), 1, s.multiplier() >= 5, 0);
    }

    /** Draws the whole ring, with the light on cell {@code light} (-1 for none). */
    public static void paintRing(BambooCasino plugin, WheelLayout wheel, int light, BiConsumer<Integer, ItemStack> put) {
        for (int i = 0; i < RING.length; i++) put.accept(RING[i], cell(plugin, wheel.cell(i), i == light));
    }

    /** Lore: what each kind of cell pays and how often it comes up. */
    public static List<String> odds(BambooCasino plugin, WheelLayout wheel) {
        GuiConfig g = plugin.gui();
        List<String> lore = new ArrayList<>();
        for (WheelLayout.Segment s : wheel.distinct()) {
            int count = wheel.count(s.id());
            lore.add(g.string(MENU + ".odds-line", "{name} &8· &7pays &f{pays} &8· &7{chance}%")
                    .replace("{name}", s.name()).replace("{pays}", pays(s))
                    .replace("{chance}", Numbers.format(100.0 * count / wheel.size())));
        }
        lore.add("");
        lore.add(g.string(MENU + ".odds-footer", "&7Every cell has the same chance."));
        return lore;
    }

    /** Lore: the last results, newest first. */
    public static List<String> history(BambooCasino plugin, Collection<WheelLayout.Segment> last) {
        List<String> lore = new ArrayList<>();
        if (last.isEmpty()) lore.add(plugin.gui().string(MENU + ".history-empty", "&8No spins yet"));
        for (WheelLayout.Segment s : last) lore.add("&8● " + s.name() + " &8(" + pays(s) + ")");
        return lore;
    }
}
