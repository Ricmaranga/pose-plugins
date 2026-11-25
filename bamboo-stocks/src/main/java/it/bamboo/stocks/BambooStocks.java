package it.bamboo.stocks;

import it.bamboo.core.BambooCore;
import it.bamboo.core.config.YamlFile;
import it.bamboo.core.plugin.BambooPlugin;
import it.bamboo.stocks.command.StocksCommand;
import it.bamboo.stocks.config.StocksSettings;
import it.bamboo.stocks.gui.StocksMenu;
import it.bamboo.stocks.market.Market;
import it.bamboo.stocks.portfolio.Broker;
import it.bamboo.stocks.portfolio.PortfolioStore;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

/**
 * bbStocks: a stock market. Companies from stocks.yml move at random every few seconds ({@link Market}); players
 * buy and sell their shares ({@link Broker}) and follow them on charts drawn in menus.
 */
public final class BambooStocks extends BambooPlugin implements Listener {

    public static final String USE_PERMISSION = "bbstocks.use";
    public static final String TRADE_PERMISSION = "bbstocks.trade";
    public static final String OTHERS_PERMISSION = "bbstocks.portfolio.others";
    public static final String ADMIN_PERMISSION = "bbstocks.admin";

    private YamlFile stocksFile;
    private StocksSettings settings;
    private PortfolioStore portfolios;
    private Market market;
    private Broker broker;

    @Override
    protected int requiredCoreApi() {
        return 4; // gui(), reloadAll/setAutoReload, PlayerFiles, SoundEffect
    }

    @Override
    protected String startupSummary() {
        int n = market.listed().size();
        if (n == 0) return "no stocks listed";
        return n + (n == 1 ? " stock" : " stocks") + (market.paused() ? ", &emarket paused" : ", market open");
    }

    @Override
    protected String adminPermission() {
        return ADMIN_PERMISSION;
    }

    @Override
    protected void onBambooEnable() {
        // Not auto-updated: companies an admin deleted must stay deleted.
        stocksFile = new YamlFile(this, "stocks.yml", false);
        settings = StocksSettings.load(getConfig(), stocksFile.get(), getLogger());
        portfolios = new PortfolioStore(this);
        broker = new Broker(this);
        market = new Market(this);
        market.start();
        new StocksCommand(this).register();
        getServer().getPluginManager().registerEvents(this, this);
        setAutoReload(settings.autoReload());
    }

    @Override
    protected void onBambooDisable() {
        if (market != null) market.stop();
        if (portfolios != null) portfolios.saveAllNow();
    }

    /** {@link #reloadAll()} already reloaded config.yml, gui.yml and messages.yml; stocks.yml is ours. */
    @Override
    protected void onReload() {
        stocksFile.reload();
        settings = StocksSettings.load(getConfig(), stocksFile.get(), getLogger());
        market.reload();
        refreshMenus();
        setAutoReload(settings.autoReload());
    }

    /** Redraws every open market menu (after each price move). */
    public void refreshMenus() {
        BambooCore core = BambooCore.getOrNull();
        if (core == null) return;
        for (StocksMenu m : core.guis().openOfType(StocksMenu.class)) {
            try {
                m.onTick();
            } catch (RuntimeException e) {
                getLogger().log(java.util.logging.Level.WARNING, "Could not redraw a market menu", e);
            }
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        portfolios.release(event.getPlayer().getUniqueId());
    }

    // ------------------------------------------------------------------ accessors

    public StocksSettings settings() {
        return settings;
    }

    public PortfolioStore portfolios() {
        return portfolios;
    }

    public Market market() {
        return market;
    }

    public Broker broker() {
        return broker;
    }
}
