package it.bamboo.stocks.portfolio;

import it.bamboo.core.storage.PlayerFiles;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;

import java.util.Map;
import java.util.UUID;

/** {@code players/<uuid>.yml}: each player's shares, saved in the background after every trade. */
public final class PortfolioStore extends PlayerFiles<Portfolio> {

    public PortfolioStore(Plugin plugin) {
        super(plugin, "players");
    }

    @Override
    protected Portfolio create(UUID id) {
        return new Portfolio(id);
    }

    @Override
    protected Portfolio read(UUID id, YamlConfiguration yaml) {
        Portfolio p = new Portfolio(id);
        ConfigurationSection h = yaml.getConfigurationSection("holdings");
        if (h != null) {
            for (String stock : h.getKeys(false)) {
                p.load(stock, h.getLong(stock + ".shares"), h.getDouble(stock + ".cost"));
            }
        }
        p.loadTotals(yaml.getDouble("realized"), yaml.getDouble("fees"), yaml.getLong("trades"));
        return p;
    }

    @Override
    protected String write(Portfolio p) {
        YamlConfiguration y = new YamlConfiguration();
        for (Map.Entry<String, Portfolio.Holding> e : p.holdings().entrySet()) {
            y.set("holdings." + e.getKey() + ".shares", e.getValue().shares());
            y.set("holdings." + e.getKey() + ".cost", e.getValue().cost());
        }
        y.set("realized", p.realized());
        y.set("fees", p.fees());
        y.set("trades", p.trades());
        return y.saveToString();
    }
}
