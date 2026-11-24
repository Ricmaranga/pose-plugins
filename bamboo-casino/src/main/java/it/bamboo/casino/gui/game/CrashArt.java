package it.bamboo.casino.gui.game;

import it.bamboo.casino.gui.Icons;
import it.bamboo.core.gui.GuiConfig;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.IntPredicate;
import java.util.random.RandomGenerator;

/** Drawing shared by the solo and the live crash menus: the scrolling sky, the rocket, its flame and the explosion. */
public final class CrashArt {

    public static final String MENU = "crash-menu";
    public static final int SKY_ROWS = 5;

    private CrashArt() {
    }

    /** A field of stars that scrolls down while the rocket climbs. Rows top to bottom. */
    public static final class Stars {
        private final boolean[][] cells;

        public Stars(int cols, RandomGenerator rng) {
            cells = new boolean[SKY_ROWS][cols];
            for (boolean[] row : cells) for (int c = 0; c < cols; c++) row[c] = rng.nextInt(7) == 0;
        }

        public void scroll(RandomGenerator rng) {
            for (int row = SKY_ROWS - 1; row > 0; row--) cells[row] = cells[row - 1].clone();
            boolean[] top = new boolean[cells[0].length];
            for (int c = 0; c < top.length; c++) top[c] = rng.nextInt(6) == 0;
            cells[0] = top;
        }

        public int cols() {
            return cells[0].length;
        }

        boolean at(int row, int col) {
            return cells[row][col];
        }
    }

    /** Ticks between two scrolls of the sky: the higher the multiplier, the faster it scrolls. */
    public static int scrollEvery(double multiplier) {
        return (int) Math.max(1, 6 - Math.floor(Math.log(Math.max(1, multiplier)) / Math.log(2) * 2));
    }

    public static Material sky(GuiConfig g, double m, boolean crashed) {
        if (crashed) return g.material(MENU + ".sky.crashed", Material.RED_STAINED_GLASS_PANE);
        if (m < 1.5) return g.material(MENU + ".sky.low", Material.LIGHT_BLUE_STAINED_GLASS_PANE);
        if (m < 3) return g.material(MENU + ".sky.mid", Material.BLUE_STAINED_GLASS_PANE);
        if (m < 10) return g.material(MENU + ".sky.high", Material.PURPLE_STAINED_GLASS_PANE);
        return g.material(MENU + ".sky.space", Material.BLACK_STAINED_GLASS_PANE);
    }

    /**
     * Paints the sky: rows 0-4, columns 0 to {@code stars.cols() - 1} of a 9-wide menu.
     *
     * @param skip slots to leave alone (the rocket, its flame, the multiplier)
     */
    public static void paintSky(GuiConfig g, Stars stars, double m, boolean crashed, IntPredicate skip, BiConsumer<Integer, ItemStack> put) {
        ItemStack sky = Icons.pane(sky(g, m, crashed));
        ItemStack star = Icons.pane(m < 3 ? Material.WHITE_STAINED_GLASS_PANE : g.material(MENU + ".star", Material.GLOWSTONE_DUST));
        for (int row = 0; row < SKY_ROWS; row++) {
            for (int c = 0; c < stars.cols(); c++) {
                int slot = row * 9 + c;
                if (skip.test(slot)) continue;
                put.accept(slot, stars.at(row, c) && !crashed ? star : sky);
            }
        }
    }

    public static ItemStack rocket(GuiConfig g, String multiplier) {
        return Icons.named(new ItemStack(g.material(MENU + ".rocket", Material.FIREWORK_ROCKET)), "&f&l" + multiplier, List.of());
    }

    public static ItemStack explosion(GuiConfig g, String multiplier) {
        return Icons.named(new ItemStack(g.material(MENU + ".explosion", Material.FIRE_CHARGE)),
                g.string(MENU + ".exploded-name", "&c&lBOOM! &7{multiplier}").replace("{multiplier}", multiplier), List.of());
    }

    /** The flame under a flying rocket, alternating between two looks. */
    public static ItemStack flame(boolean alt) {
        return Icons.pane(alt ? Material.BLAZE_POWDER : Material.ORANGE_STAINED_GLASS_PANE);
    }
}
