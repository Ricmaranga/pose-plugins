package it.bamboo.casino.config;

import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.List;

/**
 * Betting settings of one game (or one slot machine): currency, limits and the chip buttons.
 * Any key a game section leaves out comes from {@code defaults} in config.yml.
 */
public record GameSettings(boolean enabled, String currency, double minBet, double maxBet, List<Double> chips) {

    public static final GameSettings FALLBACK = new GameSettings(true, "vault", 10, 100_000, List.of(10.0, 100.0, 1000.0, 10_000.0, 50_000.0));

    public GameSettings {
        minBet = Math.max(0.01, minBet);
        maxBet = Math.max(minBet, maxBet);
        List<Double> clean = new ArrayList<>();
        for (Double c : chips == null ? List.<Double>of() : chips) {
            if (c != null && c > 0 && Double.isFinite(c) && clean.size() < 5) clean.add(c);
        }
        chips = clean.isEmpty() ? List.of(minBet) : List.copyOf(clean);
        currency = currency == null || currency.isBlank() ? "vault" : currency.trim();
    }

    public static GameSettings from(ConfigurationSection s, GameSettings parent) {
        if (s == null) return parent;
        List<Double> chips = parent.chips;
        if (s.isList("chips")) {
            chips = new ArrayList<>();
            for (Object o : s.getList("chips", List.of())) {
                if (o instanceof Number n) chips.add(n.doubleValue());
            }
        }
        return new GameSettings(s.getBoolean("enabled", parent.enabled), s.getString("currency", parent.currency),
                s.getDouble("min-bet", parent.minBet), s.getDouble("max-bet", parent.maxBet), chips);
    }

    /** {@code amount} forced inside the limits. */
    public double clamp(double amount) {
        if (!Double.isFinite(amount)) return minBet;
        return Math.max(minBet, Math.min(maxBet, amount));
    }
}
