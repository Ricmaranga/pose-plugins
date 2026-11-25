package it.bamboo.polls;

import java.util.ArrayList;
import java.util.List;

/** Splits a long text (a question) into tooltip lines, keeping its colour codes on every line. */
public final class TextWrap {

    private TextWrap() {
    }

    /**
     * @param text  with {@code &} colour codes
     * @param width visible characters per line
     * @param style colour codes put before every line (e.g. {@code "&f"})
     */
    public static List<String> wrap(String text, int width, String style) {
        List<String> out = new ArrayList<>();
        if (text == null || text.isBlank()) return out;
        int max = Math.max(8, width);
        StringBuilder line = new StringBuilder();
        int visible = 0;
        String codes = "";      // colour codes active at the current point
        String lineStart = "";  // codes active where the current line started
        for (String word : text.trim().split("\\s+")) {
            int len = visibleLength(word);
            if (visible > 0 && visible + 1 + len > max) {
                out.add(style + lineStart + line);
                line.setLength(0);
                visible = 0;
                lineStart = codes;
            }
            if (visible > 0) {
                line.append(' ');
                visible++;
            }
            line.append(word);
            visible += len;
            codes = activeCodes(codes, word);
        }
        if (!line.isEmpty()) out.add(style + lineStart + line);
        return out;
    }

    private static int visibleLength(String s) {
        int n = 0;
        for (int i = 0; i < s.length(); i++) {
            if ((s.charAt(i) == '&' || s.charAt(i) == '§') && i + 1 < s.length() && isCode(s.charAt(i + 1))) i++;
            else n++;
        }
        return n;
    }

    /** The codes still in effect after {@code word}: a colour resets the formats before it. */
    private static String activeCodes(String before, String word) {
        StringBuilder codes = new StringBuilder(before);
        for (int i = 0; i + 1 < word.length(); i++) {
            char c = word.charAt(i), k = Character.toLowerCase(word.charAt(i + 1));
            if ((c != '&' && c != '§') || !isCode(k)) continue;
            if (k == 'r' || "0123456789abcdef".indexOf(k) >= 0) codes.setLength(0);
            if (k != 'r') codes.append('&').append(k);
            i++;
        }
        return codes.toString();
    }

    private static boolean isCode(char c) {
        return "0123456789abcdefklmnor".indexOf(Character.toLowerCase(c)) >= 0;
    }
}
