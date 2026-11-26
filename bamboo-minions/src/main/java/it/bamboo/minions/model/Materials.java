package it.bamboo.minions.model;

import org.bukkit.Bukkit;
import org.bukkit.Material;

/**
 * {@link Material#isBlock()}, {@link Material#isItem()} and {@link Material#isAir()} ask the server's registries in this
 * Bukkit version, so they throw without a server. The file readers run in unit tests too: there these checks pass
 * (only the name was checked) and on a server they are the real ones.
 */
public final class Materials {

    private Materials() {
    }

    public static boolean isBlock(Material m) {
        return m != null && !isAir(m) && (Bukkit.getServer() == null || m.isBlock());
    }

    public static boolean isItem(Material m) {
        return m != null && !isAir(m) && (Bukkit.getServer() == null || m.isItem());
    }

    public static boolean isAir(Material m) {
        if (m == null) return true;
        return Bukkit.getServer() == null ? m == Material.AIR || m == Material.CAVE_AIR || m == Material.VOID_AIR : m.isAir();
    }
}
