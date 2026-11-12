package it.bamboo.core.text;

import org.bukkit.ChatColor;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Colour codes and placeholders.
 * <p>
 * Supports {@code &a}-style codes and {@code &#RRGGBB} hex colours. Hex is translated by hand into
 * the {@code §x§r§r§g§g§b§b} form so we don't depend on BungeeCord chat, which Paper is phasing out.
 */
public final class Text {

    private static final Pattern HEX = Pattern.compile("&#([A-Fa-f0-9]{6})");
    private static final char SECTION = '§';

    private Text() {
    }

    /** Translates colour codes. {@code null} becomes an empty string. */
    public static String color(String input) {
        if (input == null || input.isEmpty()) return "";
        String withHex = input;
        if (input.indexOf("&#") >= 0) {
            Matcher m = HEX.matcher(input);
            StringBuilder sb = new StringBuilder(input.length() + 32);
            while (m.find()) {
                String hex = m.group(1).toLowerCase(java.util.Locale.ROOT);
                StringBuilder rep = new StringBuilder(14).append(SECTION).append('x');
                for (int i = 0; i < hex.length(); i++) rep.append(SECTION).append(hex.charAt(i));
                m.appendReplacement(sb, Matcher.quoteReplacement(rep.toString()));
            }
            m.appendTail(sb);
            withHex = sb.toString();
        }
        return ChatColor.translateAlternateColorCodes('&', withHex);
    }

    public static List<String> color(Collection<String> lines) {
        List<String> out = new ArrayList<>(lines == null ? 0 : lines.size());
        if (lines != null) for (String l : lines) out.add(color(l));
        return out;
    }

    /** Removes all colour codes, including untranslated {@code &} codes. */
    public static String strip(String input) {
        String s = ChatColor.stripColor(color(input));
        return s == null ? "" : s;
    }

    /**
     * Replaces {@code {key}} placeholders. Arguments are key/value pairs:
     * {@code apply("Hi {player}", "player", name)}. Values are converted with {@link String#valueOf(Object)}.
     */
    public static String apply(String text, Object... pairs) {
        if (text == null) return "";
        if (pairs == null || pairs.length < 2 || text.indexOf('{') < 0) return text;
        String out = text;
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            out = out.replace("{" + pairs[i] + "}", String.valueOf(pairs[i + 1]));
        }
        return out;
    }

    /** Same as {@link #apply(String, Object...)} with a map. */
    public static String apply(String text, Map<String, ?> values) {
        if (text == null) return "";
        if (values == null || values.isEmpty() || text.indexOf('{') < 0) return text;
        String out = text;
        for (Map.Entry<String, ?> e : values.entrySet()) {
            out = out.replace("{" + e.getKey() + "}", String.valueOf(e.getValue()));
        }
        return out;
    }

    /**
     * Applies placeholders to each line, then splits values that contain {@code \n} into extra lines.
     * This lets a single {@code {costs}} lore line expand into one line per cost.
     */
    public static List<String> applyLines(List<String> lines, Object... pairs) {
        List<String> out = new ArrayList<>();
        if (lines == null) return out;
        for (String line : lines) {
            String replaced = apply(line, pairs);
            if (replaced.indexOf('\n') >= 0) {
                for (String part : replaced.split("\n", -1)) out.add(part);
            } else {
                out.add(replaced);
            }
        }
        return out;
    }

    /** Capitalises an enum-style name: {@code ZOMBIFIED_PIGLIN -> "Zombified Piglin"}. */
    public static String prettify(String enumName) {
        if (enumName == null || enumName.isEmpty()) return "";
        String[] parts = enumName.toLowerCase(java.util.Locale.ROOT).split("_");
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p.isEmpty()) continue;
            if (!sb.isEmpty()) sb.append(' ');
            sb.append(Character.toUpperCase(p.charAt(0))).append(p.substring(1));
        }
        return sb.toString();
    }
}
