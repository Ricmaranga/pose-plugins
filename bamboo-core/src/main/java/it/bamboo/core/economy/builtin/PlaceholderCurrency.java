package it.bamboo.core.economy.builtin;

import it.bamboo.core.economy.CurrencyStyle;
import it.bamboo.core.economy.StyledCurrency;
import it.bamboo.core.text.PapiHook;
import it.bamboo.core.text.Text;
import it.bamboo.core.util.Numbers;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A currency from any other plugin (tokens, gems, ...), defined in bbCore's config under
 * {@code currencies.custom.<key>}; the id becomes {@code custom:<key>}.
 * <p>
 * The balance is read through a PlaceholderAPI placeholder and money is moved by running that plugin's own
 * commands from the console, so no code is needed for each plugin.
 * <p>
 * Why the balance is checked after every command: a mistyped command fails silently (the console prints an error,
 * nothing tells us), which would hand out purchases for free or pay sellers without taking their items. With
 * {@code verify} on, an operation only counts if the balance really changed by the amount.
 */
public final class PlaceholderCurrency extends StyledCurrency {

    /** Settings from {@code currencies.custom.<key>}. Commands use {@code {player} {uuid} {amount}}. */
    public record Settings(String placeholder, List<String> take, List<String> give, boolean wholeNumber,
                           boolean verify, String requiredPlugin) {
        public Settings {
            take = List.copyOf(take);
            give = List.copyOf(give);
            requiredPlugin = requiredPlugin == null ? "" : requiredPlugin.trim();
        }
    }

    /**
     * First number in the placeholder output: optional minus, digits with {@code ,} grouping, decimals, E notation
     * (some plugins print raw balances as {@code 1.2E7}) and a k/M/B/T suffix glued to the number.
     */
    private static final Pattern NUMBER =
            Pattern.compile("-?\\d[\\d,]*(?:\\.\\d+)?(?:[eE][+-]?\\d+)?(?:[kKmMbBtT](?![A-Za-z]))?");

    private static final Pattern UNREPLACED = Pattern.compile("%[A-Za-z0-9_.:-]+%");

    private final Logger log;
    private final Settings settings;
    private final Set<String> warned = ConcurrentHashMap.newKeySet();

    public PlaceholderCurrency(String key, CurrencyStyle style, Settings settings, Logger log) {
        super("custom:" + key, style);
        this.settings = settings;
        this.log = log;
    }

    public Settings settings() {
        return settings;
    }

    @Override
    public boolean isAvailable() {
        if (!PapiHook.isAvailable()) return false;
        return settings.requiredPlugin().isEmpty() || Bukkit.getPluginManager().isPluginEnabled(settings.requiredPlugin());
    }

    @Override
    public boolean isWholeNumber() {
        return settings.wholeNumber();
    }

    /** What the placeholder prints for this player right now (for {@code /bbcore testcurrency}). */
    public String rawBalance(Player player) {
        return PapiHook.apply(player, settings.placeholder());
    }

    @Override
    public double balance(Player player) {
        Double b = read(player);
        return b == null ? 0 : b;
    }

    @Override
    public boolean withdraw(Player player, double amount) {
        double n = amountOf(amount);
        if (n <= 0) return true;
        if (!isAvailable()) return false;
        Double before = read(player);
        if (before == null || before + tolerance(n) < n) return false;
        boolean ran = run(settings.take(), player, n);
        if (!settings.verify()) return ran;

        Double after = read(player);
        double taken = after == null ? 0 : before - after;
        if (after != null && taken >= n - tolerance(n)) return true;
        if (taken > tolerance(n)) {
            // Only part of it was taken: give that part back, the payment as a whole failed.
            run(settings.give(), player, taken);
        }
        log.warning(id() + ": took " + plain(n) + " from " + player.getName() + " but the balance went "
                + show(before) + " -> " + show(after) + ", so the payment was refused. " + HINT);
        return false;
    }

    @Override
    public boolean deposit(Player player, double amount) {
        double n = amountOf(amount);
        if (n <= 0) return true;
        if (!isAvailable()) return false;
        if (!settings.verify()) return run(settings.give(), player, n);

        Double before = read(player);
        if (before == null) return false;
        run(settings.give(), player, n);
        Double after = read(player);
        double given = after == null ? 0 : after - before;
        if (after != null && given >= n - tolerance(n)) return true;
        if (given > tolerance(n)) {
            // Something arrived (e.g. the plugin caps balances): count it as paid, so nothing is handed out twice.
            log.warning(id() + ": giving " + plain(n) + " to " + player.getName() + " only added " + plain(given) + ".");
            return true;
        }
        log.warning(id() + ": gave " + plain(n) + " to " + player.getName() + " but the balance went "
                + show(before) + " -> " + show(after) + ", so it counts as failed. " + HINT);
        return false;
    }

    private static final String HINT = "Check the command in bbCore's config.yml (currencies.custom) and run it by hand "
            + "in the console. If it works there, the placeholder probably updates late or shows a rounded number: "
            + "use the plugin's raw placeholder, or set verify: false. Test with /bbcore testcurrency.";

    // ------------------------------------------------------------------ helpers

    private Double read(Player player) {
        String raw = rawBalance(player);
        Double v = parseBalance(raw);
        if (v == null && warned.add("balance")) {
            log.warning(id() + ": the placeholder " + settings.placeholder() + " printed '" + raw + "', which is not a number."
                    + " Is its PlaceholderAPI expansion installed (/papi list)? This warning is shown once per reload.");
        }
        return v;
    }

    /** Runs every command; false if one of them was not found or reported a failure. */
    private boolean run(List<String> commands, Player player, double amount) {
        boolean ok = true;
        for (String command : commands) {
            String line = Text.apply(command, "player", player.getName(), "uuid", player.getUniqueId(), "amount", plain(amount));
            try {
                if (!Bukkit.dispatchCommand(Bukkit.getConsoleSender(), line)) ok = false;
            } catch (RuntimeException e) {
                log.warning(id() + ": the command '" + line + "' threw " + e);
                ok = false;
            }
        }
        return ok;
    }

    /** Whole currencies round up (like every price); decimal ones keep two decimals. */
    private double amountOf(double amount) {
        double n = normalize(amount);
        return isWholeNumber() ? n : Math.round(n * 100) / 100.0;
    }

    /** Placeholders of decimal currencies often print two decimals, so a reading can be off by 0.01. */
    private double tolerance(double amount) {
        return isWholeNumber() ? 1e-6 : Math.min(0.0101, amount / 2);
    }

    /** Amount as typed in a command: no grouping, no E notation. */
    String plain(double amount) {
        if (isWholeNumber()) return Long.toString(Math.round(amount));
        return BigDecimal.valueOf(amount).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }

    private static String show(Double balance) {
        return balance == null ? "?" : Numbers.format(balance);
    }

    /**
     * The balance in a placeholder's output, or null if there is no number in it. Colours, symbols and words around
     * the number are ignored: {@code "&e1,234 Tokens"} gives 1234, {@code "$1.5k"} gives 1500.
     */
    public static Double parseBalance(String raw) {
        if (raw == null) return null;
        String text = Text.strip(raw);
        if (UNREPLACED.matcher(text).find()) return null; // the expansion is missing: digits in its name are no balance
        Matcher m = NUMBER.matcher(text);
        if (!m.find()) return null;
        String number = m.group();
        if (number.indexOf('e') >= 0 || number.indexOf('E') >= 0) {
            try {
                double d = Double.parseDouble(number.replace(",", ""));
                return Double.isFinite(d) ? d : null;
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return Numbers.parseDouble(number);
    }
}
