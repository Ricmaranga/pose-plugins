package it.bamboo.casino.gui;

import it.bamboo.casino.BambooCasino;
import it.bamboo.casino.session.Tickable;
import it.bamboo.core.BambooCore;
import it.bamboo.core.gui.BambooGui;
import it.bamboo.core.gui.GuiConfig;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;

/**
 * Lights up a menu when the player wins ({@code win-flash} in gui.yml). Every blank pane (the frame, the felt, the sky,
 * the lamps) takes the flash colours in turn, with the normal menu between two flashes. Named items (cards, numbers,
 * reels, buttons' icons) stay as they are and every button keeps working. Purely visual: the round is already paid.
 * <p>
 * It stops by itself when the menu closes or the player starts a new round in it.
 */
public final class WinFlash implements Tickable {

    private static final List<String> COLORS = List.of("YELLOW_STAINED_GLASS_PANE", "LIME_STAINED_GLASS_PANE");
    private static final List<String> BIG_COLORS = List.of("RED_STAINED_GLASS_PANE", "ORANGE_STAINED_GLASS_PANE",
            "YELLOW_STAINED_GLASS_PANE", "LIME_STAINED_GLASS_PANE", "LIGHT_BLUE_STAINED_GLASS_PANE", "MAGENTA_STAINED_GLASS_PANE");

    private final BambooGui<?> gui;
    private final List<ItemStack> colors;
    /** Lit and unlit frames: two per flash. */
    private final int frames;
    private final int ticksPerFrame;
    private int ticks;

    private WinFlash(BambooGui<?> gui, List<ItemStack> colors, int flashes, int ticksPerFrame) {
        this.gui = gui;
        this.colors = colors;
        this.frames = flashes * 2;
        this.ticksPerFrame = ticksPerFrame;
    }

    /** Flashes the casino menu {@code player} has open, if any. */
    public static void play(BambooCasino plugin, Player player, boolean big) {
        BambooCore core = BambooCore.getOrNull();
        if (player == null || core == null) return;
        BambooGui<?> open = core.guis().get(player);
        if (open != null && open.getPlugin() == plugin) play(plugin, open, big);
    }

    /** Flashes {@code gui}; a big win flashes longer, in more colours. */
    public static void play(BambooCasino plugin, BambooGui<?> gui, boolean big) {
        GuiConfig g = plugin.gui();
        if (!g.flag("win-flash.enabled", true)) return;
        List<ItemStack> colors = new ArrayList<>();
        for (String name : g.lines(big ? "win-flash.big-colors" : "win-flash.colors", big ? BIG_COLORS : COLORS)) {
            Material m = Material.matchMaterial(name.trim());
            if (m != null && m.isItem() && !m.isAir()) colors.add(Icons.pane(m));
        }
        int flashes = Math.max(0, Math.min(40, g.number(big ? "win-flash.big-flashes" : "win-flash.flashes", big ? 10 : 4)));
        if (colors.isEmpty() || flashes == 0) return;
        WinFlash flash = new WinFlash(gui, colors, flashes, Math.max(1, Math.min(20, g.number("win-flash.ticks", 3))));
        if (gui instanceof GameMenu menu) {
            // A second win while the first still flashes replaces it.
            if (menu.flash != null) plugin.animator().stop(menu.flash);
            menu.flash = flash;
        }
        plugin.animator().play(flash);
    }

    @Override
    public boolean tick() {
        if (!showing() || newRound()) return false;
        if (ticks++ % ticksPerFrame != 0) return true;
        int frame = (ticks - 1) / ticksPerFrame;
        gui.refresh(); // the menu as it is now...
        if (frame >= frames) return false;
        if (frame % 2 == 0) paint(colors.get(frame / 2 % colors.size())); // ...lit up every other frame
        return true;
    }

    @Override
    public void finish() {
        if (showing() && !newRound()) gui.refresh();
    }

    private boolean showing() {
        Player p = gui.getViewer();
        return p.isOnline() && p.getOpenInventory().getTopInventory() == gui.getInventory();
    }

    /** The player started another round: its animation draws the menu now. */
    private boolean newRound() {
        return gui instanceof GameMenu menu && (menu.roundRunning() || menu.flash != this);
    }

    private void paint(ItemStack lit) {
        Inventory inv = gui.getInventory();
        for (int slot = 0; slot < inv.getSize(); slot++) {
            if (isBackground(inv.getItem(slot))) inv.setItem(slot, lit);
        }
    }

    /** A pane with a blank name: background, frame, felt, sky, lamps. */
    static boolean isBackground(ItemStack item) {
        if (item == null || !item.getType().name().endsWith("GLASS_PANE")) return false;
        ItemMeta meta = item.getItemMeta();
        return meta == null || !meta.hasDisplayName() || meta.getDisplayName().isBlank();
    }
}
