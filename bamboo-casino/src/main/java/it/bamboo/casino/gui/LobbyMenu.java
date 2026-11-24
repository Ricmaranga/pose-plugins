package it.bamboo.casino.gui;

import it.bamboo.casino.BambooCasino;
import it.bamboo.casino.Game;
import it.bamboo.casino.config.GameSettings;
import it.bamboo.casino.live.LiveTable;
import it.bamboo.casino.stats.StatsStore;
import it.bamboo.core.gui.BambooGui;
import it.bamboo.core.gui.GuiButton;
import it.bamboo.core.gui.GuiConfig;
import it.bamboo.core.gui.ItemTemplate;
import it.bamboo.core.text.Text;
import it.bamboo.core.util.Numbers;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.EnumMap;
import java.util.Map;

/**
 * {@code /casino}: every game, the player's totals and the leaderboard.
 * <pre>
 *  ·  ·  ·  · [you] ·  ·  ·  ·
 *  ·  BLACKJACK  ·  ROULETTE  ·  BACCARAT  ·  SLOTS  ·
 *  ·  ·  ·  ·  ·  ·  ·  ·  ·
 *  ·  CRASH  ·  WHEEL  ·  PLINKO  ·  COINFLIP  ·
 *  ·  ·  ·  ·  top ·  ·  ·  close
 * </pre>
 */
public final class LobbyMenu extends BambooGui<BambooCasino> {

    public static final String MENU = "lobby";
    private static final Map<Game, ItemTemplate> DEFAULTS = new EnumMap<>(Game.class);

    static {
        DEFAULTS.put(Game.BLACKJACK, game(10, Material.PAPER, "&f&lBlackjack", "&7Beat the dealer to 21.", "&7Blackjack pays 3:2."));
        DEFAULTS.put(Game.ROULETTE, game(12, Material.CLOCK, "&c&lRoulette", "&7Red or black? Pick a number", "&7and watch the wheel."));
        DEFAULTS.put(Game.BACCARAT, game(14, Material.MAP, "&9&lBaccarat", "&7Player, Banker or Tie:", "&7closest to 9 wins."));
        DEFAULTS.put(Game.SLOTS, game(16, Material.GOLD_BLOCK, "&e&lSlot machines", "&7Spin the reels on {machines}", "&7different machines."));
        DEFAULTS.put(Game.CRASH, game(28, Material.FIREWORK_ROCKET, "&a&lCrash", "&7Cash out before the", "&7rocket explodes!"));
        DEFAULTS.put(Game.WHEEL, game(30, Material.SUNFLOWER, "&6&lWheel of Fortune", "&7Spin the wheel for", "&7up to {wheel_max}."));
        DEFAULTS.put(Game.PLINKO, game(32, Material.SNOWBALL, "&b&lPlinko", "&7Drop the ball, hit the", "&7edges for big wins."));
        DEFAULTS.put(Game.COINFLIP, game(34, Material.GOLD_NUGGET, "&d&lCoinflip", "&7Bet against another player.", "&7Open coinflips: &f{coinflips}"));
    }

    private static ItemTemplate game(int slot, Material m, String name, String l1, String l2) {
        return ItemTemplate.of(slot, m, name, l1, l2, "", "&7Bet: &f{min} &7- &f{max}", "", "&aClick to play");
    }

    public LobbyMenu(BambooCasino plugin, Player viewer) {
        super(plugin, viewer, plugin.gui().string(MENU + ".title", "&8&lCasino"), Math.max(3, Math.min(6, plugin.gui().number(MENU + ".rows", 5))));
    }

    @Override
    protected void build() {
        GuiConfig g = plugin.gui();
        StatsStore.Summary s = plugin.stats().summary(viewer.getUniqueId());
        String cur = plugin.settings().leaderboardCurrency();
        setButton(g.template(MENU + ".player", ItemTemplate.of(4, Material.PLAYER_HEAD, "&e{player}",
                        "&7Games played: &f{plays}", "&7Won: &f{wins}", "&7Total bet: &f{wagered}", "&7Profit: {profit}",
                        "&7Biggest payout: &f{biggest}"))
                .toBuilder("player", viewer.getName(), "plays", Numbers.format(s.plays()), "wins", Numbers.format(s.wins()),
                        "wagered", plugin.bank().format(cur, s.wagered()),
                        "profit", (s.profit() >= 0 ? "&a" : "&c") + plugin.bank().format(cur, s.profit()),
                        "biggest", plugin.bank().format(cur, s.biggest()))
                .skullOwner(viewer).build());

        double wheelMax = 0;
        for (var seg : plugin.settings().wheel().cells()) wheelMax = Math.max(wheelMax, seg.multiplier());
        for (Game game : Game.values()) {
            GameSettings gs = plugin.settings().game(game);
            if (!gs.enabled()) continue;
            boolean allowed = viewer.hasPermission(game.permission());
            ItemTemplate t = g.template(MENU + ".games." + game.id(), DEFAULTS.get(game));
            GuiButton.Builder b = t.toBuilder("min", plugin.bank().format(gs.currency(), gs.minBet()),
                    "max", plugin.bank().format(gs.currency(), gs.maxBet()), "machines", plugin.machines().all().size(),
                    "wheel_max", Numbers.format(wheelMax) + "x", "coinflips", plugin.coinflips().offers().size());
            if (!allowed) b.addLore(g.string(MENU + ".no-permission", "&cYou can't play this game."));
            // open() defers itself while a click is being handled, so this is safe from a click.
            else b.onClick(e -> Menus.open(plugin, viewer, game, null));
            LiveTable live = plugin.live().table(game);
            if (live != null && live.isOpen()) {
                String line = switch (live.phase()) {
                    case BETTING -> g.string(MENU + ".live-betting", "&c● LIVE &7· {players} player(s) · bets close in {seconds}s");
                    case PLAYING, RESULT -> g.string(MENU + ".live-playing", "&c● LIVE &7· round in progress");
                    case IDLE -> g.string(MENU + ".live-idle", "&c● LIVE &7· everyone plays the same round");
                };
                b.addLore("");
                b.addLore(Text.apply(line, "players", live.bets().size(), "seconds", live.secondsLeft()));
                if (live.phase() == LiveTable.Phase.BETTING) b.glow(true);
            }
            setButton(b.build());
        }

        setButton(g.template(MENU + ".top", ItemTemplate.of(40, Material.GOLDEN_HELMET, "&6&lTop players",
                "&7Click to see who won the most.")).toBuilder().onClick(e -> {
            close();
            viewer.performCommand("casino top");
        }).build());
        setButton(g.close(MENU, 44).toBuilder().onClick(e -> close()).build());
        fillEmpty(g.filler(MENU, Material.BLACK_STAINED_GLASS_PANE));
    }
}
