package it.bamboo.core.plugin;

import it.bamboo.core.BambooCore;
import it.bamboo.core.compat.ServerVersion;
import it.bamboo.core.economy.Currency;
import it.bamboo.core.economy.builtin.VaultHook;
import it.bamboo.core.text.PapiHook;
import it.bamboo.core.text.Text;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.server.ServerLoadEvent;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.logging.Level;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The summary bbCore prints in the console once the server has loaded:
 * <pre>
 *   _     _
 *  | |__ | |__     bbCore 1.0.0 · API 6
 *  | '_ \| '_ \    Paper 1.21.4 · Java 21
 *  | |_) | |_) |   6 Bamboo plugins ready in 412 ms
 *  |_.__/|_.__/    Files in plugins/bbPlugins/
 *
 *   ✔ bbCasino      1.0.0  8 games, 3 slot machines
 *   ✖ bbStocks      1.0.0  failed to start: ... (error above)
 *
 *   Currencies  vault (EssentialsX Economy), exp_levels, exp_points
 *   Hooks       PlaceholderAPI, ViaVersion
 * </pre>
 * One line per Bamboo plugin: its version and what it loaded ({@link BambooPlugin#startupSummary()}), or why it isn't
 * running. Printed on {@link ServerLoadEvent}, when every plugin is enabled, or on the next tick when bbCore was
 * enabled later by a plugin manager (that event doesn't come then). {@code startup-message: false} in bbCore's
 * config.yml turns it off.
 */
public final class StartupMessage implements Listener {

    /** "bb" in figlet's standard font: the first b light green, the second dark green. */
    private static final String[] LOGO = {
            "&a _    &2 _     ",
            "&a| |__ &2| |__  ",
            "&a| '_ \\&2| '_ \\ ",
            "&a| |_) &2| |_) |",
            "&a|_.__/&2|_.__/ ",
    };
    /** Width of the longest label, "Currencies". */
    private static final int LABEL_WIDTH = 10;
    /** Visible characters after a label before the list wraps: lines stay within 80 columns on Paper's console. */
    static final int LIST_WIDTH = 50;
    /** A number not glued to a colour code ({@code &2}, {@code &#12ab34}) or a word ({@code x2}). */
    private static final Pattern NUMBER = Pattern.compile("(?<![&§#\\w.,])\\d+(?:[.,]\\d+)*");

    /** A plugin's line: what it loaded, or why it isn't running ({@code running} false). */
    record Row(String name, String version, boolean running, String text) {
    }

    /** Everything the message shows, so {@link #render} needs no server. */
    record Summary(String version, int api, String server, int java, String folder, long nanos,
                   List<Row> plugins, List<String> currencies, List<String> hooks) {
    }

    private final BambooCore core;
    private final long coreNanos;
    private boolean shown;

    /** @param coreNanos how long bbCore's own enable took */
    public StartupMessage(BambooCore core, long coreNanos) {
        this.core = core;
        this.coreNanos = coreNanos;
    }

    /** Prints the message once the server has loaded (call from bbCore's onEnable). */
    public void schedule() {
        core.getServer().getPluginManager().registerEvents(this, core);
        core.tasks().sync(this::show); // no ServerLoadEvent when bbCore is enabled on a running server
    }

    @EventHandler(priority = EventPriority.MONITOR)
    void onServerLoad(ServerLoadEvent event) {
        show();
        if (event.getType() == ServerLoadEvent.LoadType.RELOAD && core.isEnabled()) {
            // Measured: plugins with public event handlers (EssentialsX, Vault...) leave a whole copy behind each time.
            core.getLogger().warning("The server was started by /reload. Many plugins stay in memory after one, one more "
                    + "copy each time until a restart. For config changes use /bbcore reload all; for new plugin jars, "
                    + "restart the server.");
        }
    }

    private void show() {
        if (shown) return;
        shown = true;
        HandlerList.unregisterAll(this);
        if (!core.isEnabled()) return;
        List<String> lines;
        try {
            lines = render(gather(), unicode(consoleCharset()));
        } catch (RuntimeException | LinkageError e) {
            core.getLogger().log(Level.WARNING, "Could not write the startup message", e);
            return;
        }
        CommandSender console = Bukkit.getConsoleSender();
        for (String line : lines) console.sendMessage(line);
    }

    // ------------------------------------------------------------------ what the server has

    private Summary gather() {
        List<Row> rows = new ArrayList<>();
        long nanos = coreNanos;
        for (Plugin p : core.getServer().getPluginManager().getPlugins()) {
            if (p == core || !isBamboo(p)) continue;
            String name = p.getName(), version = p.getDescription().getVersion();
            if (p instanceof BambooPlugin b) {
                if (b.isEnabled()) {
                    nanos += b.enableNanos;
                    rows.add(new Row(name, version, true, summaryOf(b)));
                } else {
                    rows.add(new Row(name, version, false, b.startFailure == null ? "disabled" : b.startFailure));
                }
            } else {
                rows.add(new Row(name, version, p.isEnabled(), p.isEnabled() ? "" : "disabled"));
            }
        }

        List<String> currencies = new ArrayList<>();
        List<Currency> all = new ArrayList<>(core.currencies().all());
        all.sort(Comparator.comparing((Currency c) -> !"vault".equals(c.id()))); // money first, the rest by id
        for (Currency c : all) currencies.add(describe(c));
        List<String> hooks = new ArrayList<>();
        if (PapiHook.isAvailable()) hooks.add("&fPlaceholderAPI");
        if (core.clientVersion().isViaAvailable()) hooks.add("&fViaVersion");
        if (core.worth().exists()) hooks.add("&fEssentials worth.yml");

        File parent = core.getDataFolder().getAbsoluteFile().getParentFile();
        String folder = parent != null && PluginFolders.PARENT.equalsIgnoreCase(parent.getName())
                ? PluginFolders.display(parent) + "/" : null;
        return new Summary(core.getDescription().getVersion(), BambooCore.apiVersion(),
                serverName() + " " + ServerVersion.current(), Runtime.version().feature(), folder, nanos,
                rows, currencies, hooks);
    }

    /** Bamboo plugins, and other plugins that can't run without bbCore. */
    private static boolean isBamboo(Plugin p) {
        if (p instanceof BambooPlugin) return true;
        for (String d : p.getDescription().getDepend()) if ("bbCore".equalsIgnoreCase(d)) return true;
        return false;
    }

    private String summaryOf(BambooPlugin plugin) {
        try {
            String s = plugin.startupSummary();
            return s == null ? "" : s.strip();
        } catch (RuntimeException | LinkageError e) {
            core.getLogger().log(Level.FINE, plugin.getName() + "'s startup summary failed", e);
            return "";
        }
    }

    private static String describe(Currency c) {
        boolean available;
        try {
            available = c.isAvailable();
        } catch (RuntimeException | LinkageError e) {
            available = false;
        }
        if ("vault".equals(c.id())) {
            if (!available) return "&cvault &8(no economy plugin)";
            String economy = VaultHook.providerName(c);
            return economy == null || economy.isBlank() ? "&fvault" : "&fvault &8(" + economy.strip() + ")";
        }
        return available ? "&f" + c.id() : "&c" + c.id() + " &8(not available)";
    }

    /** "Paper", "Purpur", "Spigot" (which calls itself CraftBukkit)... */
    private static String serverName() {
        String name = Bukkit.getName();
        if ("CraftBukkit".equals(name)) {
            try {
                Class.forName("org.spigotmc.SpigotConfig", false, StartupMessage.class.getClassLoader());
                return "Spigot";
            } catch (ClassNotFoundException | LinkageError ignored) {
                // plain CraftBukkit
            }
        }
        return name;
    }

    /** The encoding of the real console, before the server redirected System.out into its logger. */
    private static Charset consoleCharset() {
        String name = System.getProperty("stdout.encoding");
        try {
            return name == null || name.isBlank() ? Charset.defaultCharset() : Charset.forName(name);
        } catch (RuntimeException e) {
            return StandardCharsets.US_ASCII;
        }
    }

    /** Whether ✔ ✖ · come out right; a console that can't show them (Windows code pages, Docker without a locale) gets + x -. */
    static boolean unicode(Charset console) {
        try {
            return console.newEncoder().canEncode("✔✖·");
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** "NullPointerException: Cannot invoke ...", on one short line (also for {@code /bbcore reload all}). */
    public static String describe(Throwable t) {
        String text = t.getClass().getSimpleName();
        if (text.isEmpty()) text = t.getClass().getName();
        String message = t.getMessage();
        if (message != null && !message.isBlank()) text += ": " + message.strip().replaceAll("\\s+", " ");
        return text.length() <= 60 ? text : text.substring(0, 57) + "...";
    }

    // ------------------------------------------------------------------ the text

    /** The message's lines, coloured with section signs. */
    static List<String> render(Summary s, boolean unicode) {
        String dot = unicode ? " · " : " - ";
        String[] info = {
                "",
                "&a&lbbCore &f" + s.version() + "&8" + dot + "&7API " + s.api(),
                "&7" + s.server() + "&8" + dot + "&7Java " + s.java(),
                status(s),
                s.folder() == null ? "" : "&8Files in " + s.folder(),
        };
        List<String> out = new ArrayList<>();
        out.add("");
        for (int i = 0; i < LOGO.length; i++) {
            out.add(info[i].isEmpty() ? " " + LOGO[i].stripTrailing() : " " + LOGO[i] + "   " + info[i]);
        }

        if (!s.plugins().isEmpty()) {
            out.add("");
            List<Row> rows = new ArrayList<>(s.plugins());
            rows.sort(Comparator.comparing(r -> r.name().toLowerCase(Locale.ROOT)));
            int nameWidth = 0, versionWidth = 0;
            for (Row r : rows) {
                nameWidth = Math.max(nameWidth, r.name().length());
                versionWidth = Math.max(versionWidth, r.version().length());
            }
            for (Row r : rows) {
                String mark = r.running() ? "&a" + (unicode ? "✔" : "+") : "&c" + (unicode ? "✖" : "x");
                String line = "  " + mark + " &f" + pad(r.name(), nameWidth) + "  &7";
                if (r.text().isEmpty()) {
                    out.add(line + r.version());
                } else {
                    out.add(line + pad(r.version(), versionWidth) + "  " + (r.running() ? "&7" + highlight(r.text()) : "&c" + r.text()));
                }
            }
        }

        out.add("");
        list(out, "Currencies", s.currencies().isEmpty() ? List.of("&8none") : s.currencies());
        if (!s.hooks().isEmpty()) list(out, "Hooks", s.hooks());
        out.add("");

        List<String> colored = new ArrayList<>(out.size());
        for (String line : out) colored.add(Text.color(line));
        return colored;
    }

    private static String status(Summary s) {
        int running = 0, failed = 0;
        for (Row r : s.plugins()) {
            if (r.running()) running++;
            else failed++;
        }
        if (running + failed == 0) return "&7No other Bamboo plugins installed";
        String line = "&f" + running + " &7Bamboo plugin" + (running == 1 ? "" : "s") + " ready in &f" + duration(s.nanos());
        return failed == 0 ? line : line + "&8, &c" + failed + " failed to start";
    }

    /** "Currencies  a, b, c" wrapped under the first item when it gets long. */
    private static void list(List<String> out, String label, List<String> items) {
        String indent = " ".repeat(2 + LABEL_WIDTH + 2);
        StringBuilder line = new StringBuilder("  &7" + pad(label, LABEL_WIDTH) + "  ");
        int used = 0;
        for (int i = 0; i < items.size(); i++) {
            String item = items.get(i) + (i < items.size() - 1 ? "&8," : "");
            int length = visible(item);
            if (used > 0 && used + 1 + length > LIST_WIDTH) {
                out.add(line.toString());
                line = new StringBuilder(indent);
                used = 0;
            }
            if (used > 0) {
                line.append(' ');
                used++;
            }
            line.append(item);
            used += length;
        }
        out.add(line.toString());
    }

    /** Numbers in white, the rest stays in the colour around them. */
    static String highlight(String text) {
        Matcher m = NUMBER.matcher(text);
        return m.replaceAll(r -> Matcher.quoteReplacement("&f" + r.group() + "&7"));
    }

    /** "412 ms", "1.3 s". */
    static String duration(long nanos) {
        long ms = Math.max(0, Math.round(nanos / 1_000_000.0));
        return ms < 1000 ? ms + " ms" : String.format(Locale.ROOT, "%.1f s", ms / 1000.0);
    }

    private static int visible(String text) {
        return Text.strip(text).length();
    }

    private static String pad(String text, int width) {
        return text.length() >= width ? text : text + " ".repeat(width - text.length());
    }
}
