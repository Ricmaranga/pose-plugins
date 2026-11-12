package it.bamboo.core.compat;

import org.bukkit.Bukkit;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parsed server version plus the matching network protocol number.
 * <p>
 * Fixes Trophies 2.0.1's mapping, where every 1.21.x server was reported as protocol 767.
 */
public final class ServerVersion {

    private static final Pattern VERSION = Pattern.compile("(\\d+)\\.(\\d+)(?:\\.(\\d+))?");
    private static volatile ServerVersion current;

    private final int major;
    private final int minor;
    private final int patch;

    private ServerVersion(int major, int minor, int patch) {
        this.major = major;
        this.minor = minor;
        this.patch = patch;
    }

    /** The running server's version (parsed once from {@code Bukkit.getBukkitVersion()}). */
    public static ServerVersion current() {
        ServerVersion v = current;
        if (v == null) {
            v = parse(Bukkit.getBukkitVersion());
            current = v;
        }
        return v;
    }

    /** Parses strings like {@code "1.21.4-R0.1-SNAPSHOT"}. Unknown input becomes 1.20.6 (our minimum). */
    public static ServerVersion parse(String text) {
        if (text != null) {
            Matcher m = VERSION.matcher(text);
            if (m.find()) {
                int ma = Integer.parseInt(m.group(1));
                int mi = Integer.parseInt(m.group(2));
                int pa = m.group(3) == null ? 0 : Integer.parseInt(m.group(3));
                return new ServerVersion(ma, mi, pa);
            }
        }
        return new ServerVersion(1, 20, 6);
    }

    public boolean isAtLeast(int major, int minor, int patch) {
        if (this.major != major) return this.major > major;
        if (this.minor != minor) return this.minor > minor;
        return this.patch >= patch;
    }

    /**
     * Network protocol of this version. Versions newer than the table map to the newest known protocol,
     * which is the safe direction for "is the client at least X" checks.
     */
    public int protocol() {
        if (major > 1 || minor > 21) return 773;
        if (minor < 20 || (minor == 20 && patch < 5)) return 765; // below our minimum; best effort
        if (minor == 20) return 766;                               // 1.20.5 / 1.20.6
        return switch (patch) {
            case 0, 1 -> 767;
            case 2, 3 -> 768;
            case 4 -> 769;
            case 5 -> 770;
            case 6 -> 771;
            case 7, 8 -> 772;
            default -> 773;                                         // 1.21.9+
        };
    }

    public int major() {
        return major;
    }

    public int minor() {
        return minor;
    }

    public int patch() {
        return patch;
    }

    @Override
    public String toString() {
        return major + "." + minor + "." + patch;
    }
}
