package it.bamboo.casino.engine.roulette;

import java.util.Locale;
import java.util.random.RandomGenerator;

/**
 * Roulette wheels. Pockets are numbers 0-36, and {@link #DOUBLE_ZERO} (37) for the American "00".
 * The pocket order is the real wheel's, so the spinning strip in the menu looks like a real wheel passing by.
 */
public enum Roulette {

    EUROPEAN(new int[]{0, 32, 15, 19, 4, 21, 2, 25, 17, 34, 6, 27, 13, 36, 11, 30, 8, 23, 10, 5, 24, 16, 33, 1, 20, 14,
            31, 9, 22, 18, 29, 7, 28, 12, 35, 3, 26}),
    AMERICAN(new int[]{0, 28, 9, 26, 30, 11, 7, 20, 32, 17, 5, 22, 34, 15, 3, 24, 36, 13, 1, 37, 27, 10, 25, 29, 12, 8,
            19, 31, 18, 6, 21, 33, 16, 4, 23, 35, 14, 2});

    public static final int DOUBLE_ZERO = 37;

    public enum Color {RED, BLACK, GREEN}

    private static final boolean[] RED = new boolean[38];

    static {
        for (int n : new int[]{1, 3, 5, 7, 9, 12, 14, 16, 18, 19, 21, 23, 25, 27, 30, 32, 34, 36}) RED[n] = true;
    }

    private final int[] order;

    Roulette(int[] order) {
        this.order = order;
    }

    public static Roulette parse(String text) {
        return text != null && text.trim().toLowerCase(Locale.ROOT).startsWith("am") ? AMERICAN : EUROPEAN;
    }

    /** Pockets in wheel order. */
    public int[] order() {
        return order.clone();
    }

    public int size() {
        return order.length;
    }

    public int pocketAt(int wheelIndex) {
        return order[Math.floorMod(wheelIndex, order.length)];
    }

    public int indexOf(int pocket) {
        for (int i = 0; i < order.length; i++) if (order[i] == pocket) return i;
        return -1;
    }

    /** Uniformly random wheel index. */
    public int spin(RandomGenerator rng) {
        return rng.nextInt(order.length);
    }

    /** Share of every bet paid back on average (every bet type has the same edge on a given wheel). */
    public double rtp() {
        return 36.0 / order.length;
    }

    public static Color color(int pocket) {
        if (pocket == 0 || pocket == DOUBLE_ZERO) return Color.GREEN;
        return RED[pocket] ? Color.RED : Color.BLACK;
    }

    public static String label(int pocket) {
        return pocket == DOUBLE_ZERO ? "00" : String.valueOf(pocket);
    }

    public static boolean isZero(int pocket) {
        return pocket == 0 || pocket == DOUBLE_ZERO;
    }
}
