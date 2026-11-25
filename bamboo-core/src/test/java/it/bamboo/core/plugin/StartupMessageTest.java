package it.bamboo.core.plugin;

import it.bamboo.core.text.Text;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StartupMessageTest {

    private static StartupMessage.Summary summary(List<StartupMessage.Row> plugins, List<String> currencies) {
        return new StartupMessage.Summary("1.0.0", 6, "Paper 1.21.4", 21, "plugins/bbPlugins/", 412_000_000L,
                plugins, currencies, List.of("&fPlaceholderAPI"));
    }

    private static List<StartupMessage.Row> family() {
        return List.of(
                new StartupMessage.Row("bbCasino", "1.0.0", true, "8 games, 3 slot machines"),
                new StartupMessage.Row("bbBattlepass", "1.10.2", true, "2 passes, 1 running"),
                new StartupMessage.Row("bbStocks", "1.0.0", false, "failed to start: IllegalStateException: boom (error above)"),
                new StartupMessage.Row("MyAddon", "3.1", true, ""));
    }

    /** What the console shows: no colour codes. */
    private static List<String> plain(List<String> lines) {
        List<String> out = new ArrayList<>();
        for (String l : lines) out.add(Text.strip(l));
        return out;
    }

    @Test
    void theInfoStartsInTheSameColumnNextToTheLogo() {
        List<String> lines = plain(StartupMessage.render(summary(family(), List.of("&fvault")), true));
        assertEquals("", lines.get(0));
        assertEquals("  _     _", lines.get(1));
        assertTrue(lines.get(2).startsWith(" | |__ | |__     bbCore 1.0.0 · API 6"), lines.get(2));
        assertEquals(17, lines.get(3).indexOf("Paper 1.21.4 · Java 21"));
        assertEquals(17, lines.get(4).indexOf("3 Bamboo plugins ready in 412 ms, 1 failed to start"));
        assertEquals(" |_.__/|_.__/    Files in plugins/bbPlugins/", lines.get(5));
    }

    @Test
    void pluginLinesLineUpAndFailuresSayWhy() {
        List<String> lines = plain(StartupMessage.render(summary(family(), List.of("&fvault")), true));
        String battlepass = find(lines, "bbBattlepass"), casino = find(lines, "bbCasino"), stocks = find(lines, "bbStocks");
        assertEquals("  ✔ bbBattlepass  1.10.2  2 passes, 1 running", battlepass);
        assertEquals(battlepass.indexOf("1.10.2"), casino.indexOf("1.0.0"));
        assertEquals(battlepass.indexOf("2 passes"), casino.indexOf("8 games"));
        assertTrue(stocks.startsWith("  ✖ bbStocks"), stocks);
        assertTrue(stocks.endsWith("failed to start: IllegalStateException: boom (error above)"), stocks);
        assertEquals("  ✔ MyAddon       3.1", find(lines, "MyAddon"), "nothing to say: no trailing spaces");
        // Alphabetical, whatever the load order.
        assertTrue(lines.indexOf(battlepass) < lines.indexOf(casino));
        assertTrue(lines.indexOf(casino) < lines.indexOf(find(lines, "MyAddon")));
    }

    @Test
    void consolesWithoutUnicodeGetPlainAscii() {
        for (String line : plain(StartupMessage.render(summary(family(), List.of("&fvault &8(EssentialsX Economy)")), false))) {
            for (char c : line.toCharArray()) assertTrue(c < 128, "not ASCII in: " + line);
        }
        assertTrue(StartupMessage.unicode(StandardCharsets.UTF_8));
        assertFalse(StartupMessage.unicode(StandardCharsets.US_ASCII));
        assertFalse(StartupMessage.unicode(StandardCharsets.ISO_8859_1), "has · but not ✔");
    }

    @Test
    void longListsWrapUnderTheirFirstItem() {
        List<String> currencies = new ArrayList<>();
        for (int i = 0; i < 12; i++) currencies.add("&fcustom:gems" + i);
        List<String> lines = plain(StartupMessage.render(summary(List.of(), currencies), true));
        int first = lines.indexOf(find(lines, "Currencies"));
        assertTrue(lines.get(first).startsWith("  Currencies  custom:gems0, custom:gems1,"), lines.get(first));
        assertTrue(lines.get(first + 1).startsWith(" ".repeat(14) + "custom:gems"), lines.get(first + 1));
        for (String line : lines) {
            if (line.contains("custom:")) assertTrue(line.length() <= 14 + StartupMessage.LIST_WIDTH, "too long: " + line);
        }
        assertTrue(lines.stream().anyMatch(l -> l.endsWith("custom:gems11")));
        assertTrue(lines.stream().anyMatch(l -> l.equals("  Hooks       PlaceholderAPI")));
    }

    @Test
    void aServerWithOnlyBbCoreSaysSo() {
        List<String> lines = plain(StartupMessage.render(summary(List.of(), List.of()), true));
        assertTrue(lines.get(4).endsWith("No other Bamboo plugins installed"), lines.get(4));
        assertEquals("  Currencies  none", find(lines, "Currencies"));
        assertTrue(lines.stream().noneMatch(l -> l.contains("✔") || l.contains("✖")));
    }

    @Test
    void numbersAreHighlightedButColourCodesAreLeftAlone() {
        assertEquals("&f10&7 stocks, &emarket paused", StartupMessage.highlight("10 stocks, &emarket paused"));
        assertEquals("&c3 errors", StartupMessage.highlight("&c3 errors"));
        assertEquals("version &f1.20.6&7", StartupMessage.highlight("version 1.20.6"));
        assertEquals("x2 &#12ab34 hex", StartupMessage.highlight("x2 &#12ab34 hex"));
        assertEquals("no spawners placed yet", StartupMessage.highlight("no spawners placed yet"));
    }

    @Test
    void timesAndErrorsStayShort() {
        assertEquals("412 ms", StartupMessage.duration(412_000_000L));
        assertEquals("1.3 s", StartupMessage.duration(1_260_000_000L));
        assertEquals("IllegalStateException: a b", StartupMessage.describe(new IllegalStateException("a\n   b")));
        assertEquals("NullPointerException", StartupMessage.describe(new NullPointerException()));
        String longOne = StartupMessage.describe(new RuntimeException("x".repeat(200)));
        assertEquals(60, longOne.length());
        assertTrue(longOne.endsWith("..."));
    }

    private static String find(List<String> lines, String text) {
        for (String l : lines) if (l.contains(text)) return l;
        throw new AssertionError("no line with " + text + " in " + lines);
    }
}
