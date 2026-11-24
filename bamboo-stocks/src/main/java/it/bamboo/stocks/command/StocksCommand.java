package it.bamboo.stocks.command;

import it.bamboo.core.command.BambooCommand;
import it.bamboo.core.command.CommandContext;
import it.bamboo.core.command.ReloadCommand;
import it.bamboo.core.command.SubCommand;
import it.bamboo.core.util.Numbers;
import it.bamboo.stocks.BambooStocks;
import it.bamboo.stocks.Format;
import it.bamboo.stocks.gui.MarketMenu;
import it.bamboo.stocks.gui.PortfolioMenu;
import it.bamboo.stocks.gui.StockMenu;
import it.bamboo.stocks.market.PriceHistory;
import it.bamboo.stocks.market.Stock;
import it.bamboo.stocks.portfolio.Portfolio;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** {@code /stocks} (aliases stock, stockmarket, exchange). Without arguments: the market menu. */
public final class StocksCommand {

    private final BambooStocks plugin;

    public StocksCommand(BambooStocks plugin) {
        this.plugin = plugin;
    }

    public void register() {
        BambooCommand cmd = new BambooCommand(plugin, "stocks", plugin.messages());
        cmd.onNoArgsPlayer(BambooStocks.USE_PERMISSION, p -> new MarketMenu(plugin, p).open());

        cmd.add(new SubCommand("list", List.of("prices"), BambooStocks.USE_PERMISSION, "", "Every price and how it moved today", false, 0) {
            @Override
            public void execute(CommandContext ctx) {
                List<Stock> stocks = plugin.market().listed();
                if (stocks.isEmpty()) {
                    ctx.reply("list.empty");
                    return;
                }
                ctx.reply("list.header");
                long since = System.currentTimeMillis() - PriceHistory.DAY;
                for (Stock s : stocks) {
                    ctx.reply("list.line", "ticker", s.id(), "company", s.name(), "price", Format.number(s.price()),
                            "change", change(s.changeSince(since)));
                }
            }
        });
        cmd.add(new SubCommand("view", List.of("chart", "info"), BambooStocks.USE_PERMISSION, "<ticker>", "Open a company's chart", true, 1) {
            @Override
            public void execute(CommandContext ctx) {
                Stock s = listed(ctx, ctx.arg(0));
                if (s != null) new StockMenu(plugin, ctx.player(), s.id()).open();
            }

            @Override
            public List<String> tabComplete(CommandContext ctx) {
                return ctx.size() == 1 ? plugin.market().ids() : List.of();
            }
        });
        cmd.add(new SubCommand("buy", List.of(), BambooStocks.TRADE_PERMISSION, "<ticker> <shares|max>", "Buy shares", true, 2) {
            @Override
            public void execute(CommandContext ctx) {
                Stock s = listed(ctx, ctx.arg(0));
                if (s == null) return;
                Player p = ctx.player();
                Long n = "max".equalsIgnoreCase(ctx.arg(1)) ? Long.valueOf(Math.max(1, plugin.broker().maxBuy(p, s))) : shares(ctx, ctx.arg(1));
                if (n != null) plugin.broker().buy(p, s, n);
            }

            @Override
            public List<String> tabComplete(CommandContext ctx) {
                return ctx.size() == 1 ? plugin.market().ids() : ctx.size() == 2 ? List.of("1", "10", "100", "max") : List.of();
            }
        });
        cmd.add(new SubCommand("sell", List.of(), BambooStocks.TRADE_PERMISSION, "<ticker> <shares|all>", "Sell shares", true, 2) {
            @Override
            public void execute(CommandContext ctx) {
                Stock s = listed(ctx, ctx.arg(0));
                if (s == null) return;
                Player p = ctx.player();
                long held = plugin.portfolios().get(p.getUniqueId()).shares(s.id());
                Long n = "all".equalsIgnoreCase(ctx.arg(1)) ? Long.valueOf(held) : shares(ctx, ctx.arg(1));
                if (n != null) plugin.broker().sell(p, s, n);
            }

            @Override
            public List<String> tabComplete(CommandContext ctx) {
                if (ctx.size() == 1) {
                    Player p = ctx.player();
                    return p == null ? List.of() : List.copyOf(plugin.portfolios().get(p.getUniqueId()).holdings().keySet());
                }
                return ctx.size() == 2 ? List.of("1", "10", "100", "all") : List.of();
            }
        });
        cmd.add(new SubCommand("portfolio", List.of("p", "me"), BambooStocks.USE_PERMISSION, "[player]", "What you (or a player) own", false, 0) {
            @Override
            public void execute(CommandContext ctx) {
                if (ctx.size() == 0) {
                    if (ctx.player() == null) ctx.reply("command.usage", "usage", "/" + ctx.label() + " portfolio <player>");
                    else new PortfolioMenu(plugin, ctx.player()).open();
                    return;
                }
                if (!ctx.sender().hasPermission(BambooStocks.OTHERS_PERMISSION)) {
                    ctx.reply("command.no-permission");
                    return;
                }
                ctx.knownPlayer(ctx.arg(0), target -> printPortfolio(ctx.sender(), target.getUniqueId(),
                        CommandContext.nameOf(target, ctx.arg(0))));
            }
        });

        cmd.add(new ReloadCommand(plugin, BambooStocks.ADMIN_PERMISSION, "Reload config.yml, stocks.yml, gui.yml and messages.yml"));
        cmd.add(new SubCommand("setprice", List.of(), BambooStocks.ADMIN_PERMISSION, "<ticker> <price>", "Set a price", false, 2) {
            @Override
            public void execute(CommandContext ctx) {
                Stock s = listed(ctx, ctx.arg(0));
                if (s == null) return;
                Double price = Numbers.parseDouble(ctx.arg(1));
                if (price == null || price <= 0) {
                    ctx.reply("command.invalid-number", "input", ctx.arg(1));
                    return;
                }
                plugin.market().setPrice(s, price);
                ctx.reply("admin.price-set", "ticker", s.id(), "price", Format.number(s.price()));
            }

            @Override
            public List<String> tabComplete(CommandContext ctx) {
                return ctx.size() == 1 ? plugin.market().ids() : List.of();
            }
        });
        cmd.add(new SubCommand("news", List.of(), BambooStocks.ADMIN_PERMISSION, "<ticker> <percent> [headline]",
                "Move a price with a news everyone sees", false, 2) {
            @Override
            public void execute(CommandContext ctx) {
                Stock s = listed(ctx, ctx.arg(0));
                if (s == null) return;
                Double pct = Numbers.parseDouble(ctx.arg(1).replace("%", ""));
                if (pct == null || pct <= -90 || pct > 1000) {
                    ctx.reply("admin.news-range", "input", ctx.arg(1));
                    return;
                }
                String headline = ctx.size() > 2 ? ctx.joined(2) : null;
                Stock.News n = plugin.market().sendNews(s, pct / 100.0, headline);
                ctx.reply("admin.news-sent", "ticker", s.id(), "change", Format.percent(n.move()), "headline", n.headline());
            }

            @Override
            public List<String> tabComplete(CommandContext ctx) {
                return ctx.size() == 1 ? plugin.market().ids() : ctx.size() == 2 ? List.of("10", "-10", "25", "-25") : List.of();
            }
        });
        cmd.add(new SubCommand("pause", List.of(), BambooStocks.ADMIN_PERMISSION, "", "Freeze prices and close trading", false, 0) {
            @Override
            public void execute(CommandContext ctx) {
                plugin.market().setPaused(true);
                ctx.reply("admin.paused");
            }
        });
        cmd.add(new SubCommand("resume", List.of("open"), BambooStocks.ADMIN_PERMISSION, "", "Open the market again", false, 0) {
            @Override
            public void execute(CommandContext ctx) {
                plugin.market().setPaused(false);
                ctx.reply("admin.resumed");
            }
        });
        cmd.register();
    }

    // ------------------------------------------------------------------ helpers

    private Stock listed(CommandContext ctx, String input) {
        Stock s = plugin.market().listed(input);
        if (s == null) ctx.reply("market.unknown", "input", input == null ? "" : input.toUpperCase(Locale.ROOT));
        return s;
    }

    private static Long shares(CommandContext ctx, String input) {
        Double v = Numbers.parseDouble(input);
        if (v == null || v < 1 || v > 1e15) {
            ctx.reply("trade.invalid-amount", "input", input);
            return null;
        }
        return (long) Math.floor(v);
    }

    private String change(double share) {
        String pct = Format.percent(share);
        String key = pct.startsWith("+") ? "up" : pct.startsWith("-") ? "down" : "flat";
        return plugin.messages().get("list.change-" + key, "change", pct);
    }

    private void printPortfolio(CommandSender to, UUID id, String name) {
        Portfolio p = plugin.portfolios().get(id);
        if (p.holdings().isEmpty()) plugin.messages().send(to, "portfolio.empty", "player", name);
        else {
            double worth = 0, cost = 0;
            for (Map.Entry<String, Portfolio.Holding> e : p.holdings().entrySet()) {
                Stock s = plugin.market().get(e.getKey());
                if (s != null) worth += s.price() * e.getValue().shares();
                cost += e.getValue().cost();
            }
            plugin.messages().send(to, "portfolio.header", "player", name, "value", plugin.broker().money(worth),
                    "profit", profit(worth - cost));
            for (Map.Entry<String, Portfolio.Holding> e : p.holdings().entrySet()) {
                Stock s = plugin.market().get(e.getKey());
                double value = s == null ? 0 : s.price() * e.getValue().shares();
                plugin.messages().send(to, "portfolio.line", "shares", Numbers.format(e.getValue().shares()), "ticker", e.getKey(),
                        "value", s == null ? "-" : plugin.broker().money(value), "profit", s == null ? "" : profit(value - e.getValue().cost()));
            }
            plugin.messages().send(to, "portfolio.totals", "realized", profit(p.realized()), "fees", plugin.broker().money(p.fees()),
                    "trades", Numbers.format(p.trades()));
        }
        // An offline player's file was only read for this.
        if (org.bukkit.Bukkit.getPlayer(id) == null) plugin.portfolios().release(id);
    }

    private String profit(double amount) {
        return (amount >= 0 ? "&a+" : "&c-") + plugin.broker().money(Math.abs(amount));
    }
}
