package it.bamboo.casino.gui;

import it.bamboo.casino.BambooCasino;
import it.bamboo.casino.Game;
import it.bamboo.casino.config.GameSettings;
import it.bamboo.casino.money.Stake;
import it.bamboo.casino.session.SessionManager;
import it.bamboo.casino.session.Tickable;
import it.bamboo.core.gui.BambooGui;
import it.bamboo.core.gui.GuiButton;
import it.bamboo.core.gui.GuiConfig;
import it.bamboo.core.gui.ItemTemplate;
import it.bamboo.core.util.Numbers;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.ItemStack;

import java.util.List;

/**
 * Base of every game menu: the bet bar, the round lifecycle (take the bet, animate, settle) and what happens when the
 * menu closes mid-round.
 * <p>
 * Rules every game follows: the outcome is decided before the animation starts, the animation only draws, and the
 * final step of the animation settles the round. Closing the menu mid-round calls {@link #endNow()}, which skips to
 * that final step, so a round is always paid exactly once whether the player watches it or not.
 */
public abstract class GameMenu extends BambooGui<BambooCasino> implements SessionManager.Round {

    /** Slots of the bet bar. */
    public record BarSlots(int back, int[] chips, int display, int play) {
    }

    /** Bottom row of a 6-row menu. */
    public static final BarSlots BOTTOM_BAR = new BarSlots(45, new int[]{46, 47, 48, 50, 51}, 49, 53);

    protected final Game game;
    /** Stats key: the game id, or {@code slots:<machine>}. */
    protected final String table;
    protected final GameSettings settings;
    protected double bet;
    /** Non-null while a round is running (money taken, not settled). */
    protected Stake stake;
    private Tickable animation;
    private boolean closed;
    /** The win flash lighting this menu up, if any ({@link WinFlash}). */
    WinFlash flash;

    protected GameMenu(BambooCasino plugin, Player viewer, Game game, String table, GameSettings settings, String title, int rows) {
        super(plugin, viewer, title, rows);
        this.game = game;
        this.table = table;
        this.settings = settings;
        this.bet = plugin.lastBet(viewer, table, settings);
    }

    protected static String title(BambooCasino plugin, String menu, String def, Object... placeholders) {
        return it.bamboo.core.text.Text.apply(plugin.gui().string(menu + ".title", def), placeholders);
    }

    // ------------------------------------------------------------------ round lifecycle

    protected boolean roundRunning() {
        return stake != null;
    }

    /** Takes {@code amount} and starts a round. @return the stake, or null (the player was told why) */
    protected Stake startRound(double amount) {
        if (stake != null) return null;
        if (plugin.sessions().busyElsewhere(viewer, this)) {
            SessionManager.Round other = plugin.sessions().get(viewer);
            plugin.messages().send(viewer, "bet.busy", "game", other == null ? "?" : other.tableName());
            sound("error");
            return null;
        }
        if (!viewer.hasPermission(game.permission())) {
            plugin.messages().send(viewer, "command.no-permission");
            return null;
        }
        Stake s = plugin.bank().take(viewer, game, table, settings, amount);
        if (s == null) {
            sound("error");
            return null;
        }
        stake = s;
        plugin.sessions().begin(viewer, this);
        plugin.rememberBet(viewer, table, amount);
        sound("start");
        return s;
    }

    /**
     * Pays the round and ends it: sound, chat message and, for a win while the menu is closed, the result in chat.
     *
     * @param payout everything paid back, stake included (0 = lost)
     * @return what was paid
     */
    protected double settle(double payout) {
        Stake s = stake;
        if (s == null) return 0;
        stake = null;
        plugin.sessions().end(viewer.getUniqueId(), this);
        double paid = plugin.bank().settle(s, payout);
        tellResult(plugin, viewer, s, paid, tableName(), isWatching());
        return paid;
    }

    /**
     * How a round ended, for one player: a win always in chat, a push, partial return or loss only when they were not
     * watching (in the menu the result is on screen). Sounds, and the flash of a win, only while watching.
     */
    public static void tellResult(BambooCasino plugin, Player player, Stake s, double paid, String game, boolean watching) {
        if (player == null || !player.isOnline()) return;
        Object[] ph = {"game", game, "amount", plugin.bank().format(s.currency(), paid), "bet", plugin.bank().format(s.currency(), s.amount()),
                "profit", plugin.bank().format(s.currency(), Math.max(0, paid - s.amount()))};
        double ratio = s.amount() <= 0 ? 0 : paid / s.amount();
        if (paid > s.amount() + 1e-9) {
            plugin.messages().send(player, "result.win", ph);
            if (watching) {
                boolean big = ratio >= plugin.settings().broadcast().minMultiplier();
                plugin.settings().sound(big ? "big-win" : "win").play(player);
                WinFlash.play(plugin, player, big);
            }
        } else {
            String key = Math.abs(paid - s.amount()) < 1e-9 ? "push" : paid > 0 ? "partial" : "lose";
            if (!watching) plugin.messages().send(player, "result." + key, ph);
            else plugin.settings().sound(key.equals("push") ? "push" : "lose").play(player);
        }
    }

    /** Runs an animation on the shared ticker. */
    protected void animate(Tickable t) {
        animation = t;
        plugin.animator().play(t);
    }

    protected boolean isWatching() {
        return !closed && viewer.isOnline() && viewer.getOpenInventory().getTopInventory() == inventory;
    }

    @Override
    public void open() {
        closed = false;
        super.open();
        // Reopening while open fires a close event for the old view in the middle of open(): it is open again now.
        if (viewer.isOnline() && viewer.getOpenInventory().getTopInventory() == inventory) closed = false;
    }

    @Override
    protected void onClose(InventoryCloseEvent event) {
        // During the close event the view still shows this menu, so remember it is going away.
        closed = true;
        if (stake != null) onClosedMidRound();
    }

    /** Default: skip the animation and pay. Blackjack keeps a hand waiting for a decision instead. */
    protected void onClosedMidRound() {
        endNow();
    }

    @Override
    public void endNow() {
        Tickable a = animation;
        if (a != null) {
            plugin.animator().stop(a);
            a.finish();
        }
        if (stake != null) {
            // Nothing left to decide the round: give the bet back rather than keep it.
            plugin.getLogger().warning("A " + tableName() + " round of " + viewer.getName() + " ended without a result; bet refunded.");
            plugin.bank().refund(stake);
            plugin.sessions().end(viewer.getUniqueId(), this);
            stake = null;
        }
    }

    @Override
    public void reopen() {
        open();
    }

    @Override
    public String tableName() {
        return plugin.tableName(table);
    }

    // ------------------------------------------------------------------ bet bar

    protected String money(double amount) {
        return plugin.bank().format(settings.currency(), amount);
    }

    /** Placeholders every menu understands. */
    protected Object[] betPlaceholders() {
        double balance = plugin.bank().balance(viewer, settings.currency());
        return new Object[]{"bet", money(bet), "balance", money(balance), "min", money(settings.minBet()),
                "max", money(settings.maxBet()), "game", tableName(), "player", viewer.getName()};
    }

    /**
     * Draws the back button, the chips and the bet display. While a round runs, they are shown without actions.
     * The play button is the game's own: see {@link #playButton}.
     */
    protected void drawBetBar(BarSlots s) {
        GuiConfig g = plugin.gui();
        boolean locked = betLocked();
        Object[] ph = betPlaceholders();
        if (s.back() >= 0) {
            ItemTemplate back = Icons.lobbyBack(g);
            if (locked) setButton(GuiButton.filler(s.back(), g.material("bet-bar.locked-filler", Material.GRAY_STAINED_GLASS_PANE)));
            else setButton(back.withSlot(s.back()).toBuilder(ph).onClick(e -> back()).build());
        }
        List<Double> chips = settings.chips();
        List<String> mats = g.lines("bet-bar.chip-materials", List.of("IRON_NUGGET", "GOLD_NUGGET", "EMERALD", "DIAMOND", "NETHERITE_SCRAP"));
        for (int i = 0; i < s.chips().length; i++) {
            int slot = s.chips()[i];
            if (i >= chips.size()) continue;
            double chip = chips.get(i);
            ItemTemplate t = g.template(locked ? "bet-bar.chip-locked" : "bet-bar.chip", locked
                    ? ItemTemplate.of(0, Material.GRAY_DYE, "&7{chip}", "&8Wait for the round to end")
                    : ItemTemplate.of(0, Material.GOLD_NUGGET, "&e{chip}", "&7Left-click: &a+{chip}", "&7Right-click: &c-{chip}"));
            GuiButton.Builder b = t.withSlot(slot).toBuilder(with(ph, "chip", money(chip)));
            if (!locked) {
                b.customItem(Icons.of(i < mats.size() ? mats.get(i) : "GOLD_NUGGET", Material.GOLD_NUGGET));
                b.onLeft(e -> changeBet(bet + chip)).onRight(e -> changeBet(bet - chip))
                        .onShiftLeft(e -> changeBet(bet + chip * 10)).onShiftRight(e -> changeBet(bet - chip * 10));
            }
            setButton(b.build());
        }
        ItemTemplate display = g.template("bet-bar.bet", ItemTemplate.of(0, Material.GOLD_INGOT, "&6&lBet: &e{bet}",
                "&7Balance: &f{balance}", "&7Limits: &f{min} &7- &f{max}", "",
                "&eClick: type an amount", "&eRight-click: minimum", "&eShift-click: maximum"));
        GuiButton.Builder d = display.withSlot(s.display()).toBuilder(ph);
        if (!locked) {
            d.onLeft(e -> promptBet()).onRight(e -> changeBet(settings.minBet())).onShiftLeft(e -> changeBet(maxAffordable()));
        }
        setButton(d.build());
    }

    /** True while the bet can't be changed: a round is running (live tables: bets are closed). */
    protected boolean betLocked() {
        return stake != null;
    }

    /** Where the back button goes: the lobby. */
    protected void back() {
        navigate(() -> new LobbyMenu(plugin, viewer));
    }

    /** The game's start button at {@code slot}, from gui.yml {@code <menu>.play}. */
    protected void playButton(String menu, int slot, ItemTemplate def, Runnable onPlay) {
        GuiConfig g = plugin.gui();
        if (stake != null) {
            setButton(g.template("bet-bar.running", ItemTemplate.of(0, Material.CLOCK, "&7Playing...", "&8Good luck!"))
                    .withSlot(slot).toBuilder(betPlaceholders()).build());
            return;
        }
        setButton(g.template(menu + ".play", def).withSlot(slot).toBuilder(betPlaceholders()).onClick(e -> onPlay.run()).build());
    }

    /** The highest bet within the limits the player can pay right now. */
    private double maxAffordable() {
        double balance = plugin.bank().balance(viewer, settings.currency());
        return settings.clamp(Math.min(settings.maxBet(), Math.max(settings.minBet(), Math.floor(balance * 100) / 100)));
    }

    protected void changeBet(double amount) {
        bet = settings.clamp(plugin.bank().normalize(settings.currency(), amount));
        plugin.rememberBet(viewer, table, bet);
        sound("chip");
        refresh();
    }

    private void promptBet() {
        ask("bet.enter", text -> {
            Double v = Numbers.parseDouble(text);
            if (v == null || v <= 0) plugin.messages().send(viewer, "bet.invalid", "input", text);
            else {
                bet = settings.clamp(plugin.bank().normalize(settings.currency(), v));
                plugin.rememberBet(viewer, table, bet);
            }
            open();
        }, this::open, "min", money(settings.minBet()), "max", money(settings.maxBet()));
    }

    // ------------------------------------------------------------------ drawing helpers

    /** Puts an item without a click action (animation frames). */
    protected void put(int slot, ItemStack item) {
        if (slot < 0 || slot >= inventory.getSize()) return;
        buttons.remove(slot);
        inventory.setItem(slot, item);
    }

    protected void sound(String event) {
        plugin.settings().sound(event).play(viewer);
    }

    protected void sound(String event, float pitch) {
        plugin.settings().sound(event).play(viewer, pitch);
    }

    protected Material filler(String menu, Material def) {
        return plugin.gui().filler(menu, def);
    }

    /** Placeholder arrays: the specific pairs first, because the first pair for a key wins. */
    protected static Object[] with(Object[] base, Object... more) {
        Object[] out = new Object[base.length + more.length];
        System.arraycopy(more, 0, out, 0, more.length);
        System.arraycopy(base, 0, out, more.length, base.length);
        return out;
    }

    protected static String times(double multiplier) {
        return Numbers.format(multiplier) + "x";
    }
}
