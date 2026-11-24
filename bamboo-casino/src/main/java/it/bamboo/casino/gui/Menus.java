package it.bamboo.casino.gui;

import it.bamboo.casino.BambooCasino;
import it.bamboo.casino.Game;
import it.bamboo.casino.config.MachineStore;
import it.bamboo.casino.gui.coinflip.CoinflipListMenu;
import it.bamboo.casino.gui.game.BaccaratMenu;
import it.bamboo.casino.gui.game.BlackjackMenu;
import it.bamboo.casino.gui.game.CrashMenu;
import it.bamboo.casino.gui.game.LiveCrashMenu;
import it.bamboo.casino.gui.game.LiveWheelMenu;
import it.bamboo.casino.gui.game.PlinkoMenu;
import it.bamboo.casino.gui.game.RouletteMenu;
import it.bamboo.casino.gui.game.SlotsMenu;
import it.bamboo.casino.gui.game.WheelMenu;
import it.bamboo.core.gui.BambooGui;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Locale;

/** Opens games by id ({@code blackjack}, {@code slots}, {@code slots:fruits}) with every check in one place. */
public final class Menus {

    private Menus() {
    }

    /** Opens the lobby, or the round the player left running. */
    public static void lobby(BambooCasino plugin, Player player) {
        if (plugin.sessions().resume(player)) return;
        new LobbyMenu(plugin, player).open();
    }

    /**
     * @param target a game id, optionally {@code slots:<machine>}
     * @return false if the target is unknown (nothing was opened or said)
     */
    public static boolean open(BambooCasino plugin, Player player, String target) {
        String t = target.trim().toLowerCase(Locale.ROOT);
        String machine = null;
        int colon = t.indexOf(':');
        if (colon > 0) {
            machine = t.substring(colon + 1);
            t = t.substring(0, colon);
        }
        Game game = Game.parse(t);
        if (game == null) return false;
        open(plugin, player, game, machine);
        return true;
    }

    public static void open(BambooCasino plugin, Player player, Game game, String machineId) {
        // A round left running (a blackjack hand waiting) comes first.
        if (plugin.sessions().resume(player)) return;
        if (!player.hasPermission(BambooCasino.USE_PERMISSION) || !player.hasPermission(game.permission())) {
            plugin.messages().send(player, "command.no-permission");
            return;
        }
        if (!plugin.settings().game(game).enabled()) {
            plugin.messages().send(player, "game.disabled", "game", plugin.tableName(game.id()));
            return;
        }
        BambooGui<?> menu = switch (game) {
            case BLACKJACK -> new BlackjackMenu(plugin, player);
            case ROULETTE -> new RouletteMenu(plugin, player);
            case BACCARAT -> new BaccaratMenu(plugin, player);
            // While a server-wide round runs (or always, in live mode) everyone opening the game joins it.
            case CRASH -> plugin.live().opensLive(game) ? new LiveCrashMenu(plugin, player) : new CrashMenu(plugin, player);
            case WHEEL -> plugin.live().opensLive(game) ? new LiveWheelMenu(plugin, player) : new WheelMenu(plugin, player);
            case PLINKO -> new PlinkoMenu(plugin, player);
            case COINFLIP -> new CoinflipListMenu(plugin, player, 0);
            case SLOTS -> slots(plugin, player, machineId);
        };
        if (menu != null) menu.open();
    }

    private static BambooGui<?> slots(BambooCasino plugin, Player player, String machineId) {
        if (machineId != null) {
            MachineStore.Machine m = plugin.machines().get(machineId);
            if (m == null) {
                plugin.messages().send(player, "slots.unknown", "input", machineId);
                return null;
            }
            if (!m.settings().enabled() || (!m.permission().isEmpty() && !player.hasPermission(m.permission()))) {
                plugin.messages().send(player, "slots.unavailable", "machine", m.name());
                return null;
            }
            return new SlotsMenu(plugin, player, m);
        }
        List<MachineStore.Machine> usable = SlotPickerMenu.usable(plugin, player);
        if (usable.isEmpty()) {
            plugin.messages().send(player, "slots.none");
            return null;
        }
        if (usable.size() == 1) return new SlotsMenu(plugin, player, usable.get(0));
        return new SlotPickerMenu(plugin, player, 0);
    }
}
