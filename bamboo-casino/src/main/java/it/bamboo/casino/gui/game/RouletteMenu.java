package it.bamboo.casino.gui.game;

import it.bamboo.casino.BambooCasino;
import it.bamboo.casino.Game;
import it.bamboo.casino.config.GuiConfig;
import it.bamboo.casino.engine.roulette.BetBoard;
import it.bamboo.casino.engine.roulette.BetBoard.Spot;
import it.bamboo.casino.engine.roulette.BetType;
import it.bamboo.casino.engine.roulette.Roulette;
import it.bamboo.casino.gui.GameMenu;
import it.bamboo.casino.gui.Icons;
import it.bamboo.casino.gui.LobbyMenu;
import it.bamboo.casino.session.Timeline;
import it.bamboo.core.BambooCore;
import it.bamboo.core.gui.GuiButton;
import it.bamboo.core.gui.ItemTemplate;
import it.bamboo.core.util.Numbers;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Roulette.
 * <pre>
 *  row 0   history  ·  ·  ·  ▼  ·  ·  ·  help
 *  row 1   the wheel: 9 pockets in real wheel order, the ball lands under ▼
 *  row 2   ·  RED BLACK ODD  ·  EVEN 1-18 19-36  ·
 *  row 3   ·  1-12 13-24 25-36 · COL1 COL2 COL3  ·
 *  row 4   ·  ·  clear  ·  numbers  ·  ·  ·  ·
 *  row 5   back chips chips chips [chip] chips chips · SPIN
 * </pre>
 * Choose a chip, click bets to put it down (right-click takes it back), spin. The chips stay on the table, so SPIN
 * again plays the same bets.
 */
public final class RouletteMenu extends GameMenu {

    public static final String MENU = "roulette-menu";
    private static final int POINTER = 4;
    private static final int STRIP_START = 9;
    private static final int CLEAR = 38;
    private static final int NUMBERS = 40;
    private static final int HISTORY = 0;
    private static final int MAX_HISTORY = 10;

    static final Map<BetType, Integer> SPOTS = new LinkedHashMap<>();

    static {
        SPOTS.put(BetType.RED, 19);
        SPOTS.put(BetType.BLACK, 20);
        SPOTS.put(BetType.ODD, 21);
        SPOTS.put(BetType.EVEN, 23);
        SPOTS.put(BetType.LOW, 24);
        SPOTS.put(BetType.HIGH, 25);
        SPOTS.put(BetType.DOZEN_1, 28);
        SPOTS.put(BetType.DOZEN_2, 29);
        SPOTS.put(BetType.DOZEN_3, 30);
        SPOTS.put(BetType.COLUMN_1, 32);
        SPOTS.put(BetType.COLUMN_2, 33);
        SPOTS.put(BetType.COLUMN_3, 34);
    }

    private final Roulette wheel;
    final BetBoard board = new BetBoard();
    private final List<Integer> history = new ArrayList<>();
    /** Wheel index under the pointer. */
    private int position;
    private int lastPocket = -1;
    /** The last result glows under the pointer until the next spin. */
    private boolean showResult;

    public RouletteMenu(BambooCasino plugin, Player viewer) {
        super(plugin, viewer, Game.ROULETTE, Game.ROULETTE.id(), plugin.settings().game(Game.ROULETTE),
                title(plugin, MENU, "&8Roulette"), 6);
        this.wheel = plugin.settings().roulette();
        this.position = plugin.rng().nextInt(wheel.size());
    }

    @Override
    protected void build() {
        GuiConfig g = plugin.gui();
        fillEmpty(GuiButton.filler(0, filler(MENU, Material.BLACK_STAINED_GLASS_PANE)));
        Material felt = g.material(MENU + ".felt", Material.GREEN_STAINED_GLASS_PANE);
        for (int i = 18; i < 45; i++) put(i, Icons.pane(felt));

        drawPointer();
        drawStrip(showResult);
        setButton(GuiButton.builder().slot(HISTORY).material(Material.PAPER).name(g.string(MENU + ".history-name", "&eLast results"))
                .lore(historyLore()).build());
        setButton(g.template(MENU + ".help", ItemTemplate.of(8, Material.BOOK, "&eHow to play",
                "&71. Pick a chip at the bottom.", "&72. Click bets to place it,", "&7   right-click to take it back.",
                "&73. Press &aSPIN&7.", "", "&7Red/Black, Odd/Even, 1-18/19-36: &f1:1",
                "&7Dozens and columns: &f2:1", "&7A single number: &f35:1", "&7Zero makes outside bets lose.")).toBuilder().build());

        for (Map.Entry<BetType, Integer> e : SPOTS.entrySet()) setButton(spotButton(e.getKey(), e.getValue()));
        setButton(g.template(MENU + ".clear", ItemTemplate.of(CLEAR, Material.BARRIER, "&cClear bets", "&7Take every chip back."))
                .toBuilder().onClick(e -> {
                    if (roundRunning()) return;
                    board.clear();
                    sound("chip");
                    refresh();
                }).build());
        double straight = 0;
        for (Map.Entry<Spot, Double> e : board.stakes().entrySet()) if (e.getKey().type() == BetType.STRAIGHT) straight += e.getValue();
        setButton(g.template(MENU + ".numbers", ItemTemplate.of(NUMBERS, Material.ENDER_EYE, "&dSingle numbers &7(35:1)",
                        "&7On numbers: &f{on}", "", "&eClick to choose numbers"))
                .toBuilder("on", money(straight)).glow(straight > 0).onClick(e -> {
                    if (!roundRunning()) navigate(() -> new RouletteNumbersMenu(plugin, viewer, this));
                }).build());

        drawChipBar();
    }

    // ------------------------------------------------------------------ table

    private GuiButton spotButton(BetType type, int slot) {
        GuiConfig g = plugin.gui();
        Spot spot = Spot.of(type);
        double on = board.on(spot);
        String last = lastPocket < 0 ? "" : spot.wins(lastPocket) ? g.string(MENU + ".spot-won", "&a✔ Won last spin")
                : g.string(MENU + ".spot-lost", "&8Lost last spin");
        ItemTemplate t = g.template(MENU + ".spots." + type.key(), defaultSpot(type));
        return t.withSlot(slot).toBuilder("on", money(on), "payout", type.payout() + ":1", "last", on > 0 ? last : "")
                .glow(on > 0)
                .onLeft(e -> place(spot))
                .onRight(e -> takeBack(spot))
                .onShiftRight(e -> {
                    if (roundRunning()) return;
                    board.remove(spot, Double.MAX_VALUE);
                    refresh();
                }).build();
    }

    private static ItemTemplate defaultSpot(BetType t) {
        String[] lore = {"&7Pays &f{payout}", "&7On this bet: &e{on}", "{last}", "", "&eLeft: place chip &7· &eRight: take back"};
        return switch (t) {
            case RED -> ItemTemplate.of(0, Material.RED_CONCRETE, "&c&lRED", lore);
            case BLACK -> ItemTemplate.of(0, Material.BLACK_CONCRETE, "&8&lBLACK", lore);
            case ODD -> ItemTemplate.of(0, Material.WHITE_CONCRETE, "&fODD", lore);
            case EVEN -> ItemTemplate.of(0, Material.LIGHT_GRAY_CONCRETE, "&fEVEN", lore);
            case LOW -> ItemTemplate.of(0, Material.YELLOW_CONCRETE, "&e1 - 18", lore);
            case HIGH -> ItemTemplate.of(0, Material.ORANGE_CONCRETE, "&619 - 36", lore);
            case DOZEN_1 -> ItemTemplate.of(0, Material.CYAN_CONCRETE, "&b1st 12 &7(1-12)", lore);
            case DOZEN_2 -> new ItemTemplate(0, Material.CYAN_CONCRETE, null, "&b2nd 12 &7(13-24)", List.of(lore), false, 2, 0);
            case DOZEN_3 -> new ItemTemplate(0, Material.CYAN_CONCRETE, null, "&b3rd 12 &7(25-36)", List.of(lore), false, 3, 0);
            case COLUMN_1 -> ItemTemplate.of(0, Material.PURPLE_CONCRETE, "&dColumn 1 &7(1, 4, 7...)", lore);
            case COLUMN_2 -> new ItemTemplate(0, Material.PURPLE_CONCRETE, null, "&dColumn 2 &7(2, 5, 8...)", List.of(lore), false, 2, 0);
            case COLUMN_3 -> new ItemTemplate(0, Material.PURPLE_CONCRETE, null, "&dColumn 3 &7(3, 6, 9...)", List.of(lore), false, 3, 0);
            case STRAIGHT -> ItemTemplate.of(0, Material.ENDER_EYE, "&dNumber", lore);
        };
    }

    /** Puts the selected chip on a spot, within the table limit. */
    void place(Spot spot) {
        if (roundRunning()) return;
        double chip = bet;
        if (board.total() + chip > settings.maxBet() + 1e-9) {
            plugin.messages().send(viewer, "bet.table-full", "max", money(settings.maxBet()));
            sound("error");
            return;
        }
        board.add(spot, chip);
        sound("chip");
        refreshAll();
    }

    void takeBack(Spot spot) {
        if (roundRunning()) return;
        board.remove(spot, bet);
        sound("chip");
        refreshAll();
    }

    /** Refreshes whichever roulette menu the player is looking at (this one or the number picker). */
    private void refreshAll() {
        if (BambooCore.get().guis().get(viewer) instanceof RouletteNumbersMenu picker) picker.refresh();
        else refresh();
    }

    // ------------------------------------------------------------------ chip bar (chips select, they don't add up)

    private void drawChipBar() {
        GuiConfig g = plugin.gui();
        BarSlots s = BOTTOM_BAR;
        boolean locked = roundRunning();
        Object[] ph = with(betPlaceholders(), "chip", money(bet), "total", money(board.total()));
        if (locked) setButton(GuiButton.filler(s.back(), g.material("bet-bar.locked-filler", Material.GRAY_STAINED_GLASS_PANE)));
        else setButton(g.template("bet-bar.back", ItemTemplate.of(0, Material.ARROW, "&c← Casino", "&7Back to the casino lobby"))
                .withSlot(s.back()).toBuilder(ph).onClick(e -> navigate(() -> new LobbyMenu(plugin, viewer))).build());
        List<Double> chips = settings.chips();
        List<String> mats = g.lines("bet-bar.chip-materials", List.of("IRON_NUGGET", "GOLD_NUGGET", "EMERALD", "DIAMOND", "NETHERITE_SCRAP"));
        for (int i = 0; i < s.chips().length && i < chips.size(); i++) {
            double chip = chips.get(i);
            boolean selected = Math.abs(chip - bet) < 1e-9;
            ItemTemplate t = g.template(MENU + ".chip", ItemTemplate.of(0, Material.GOLD_NUGGET, "&eChip {chip}",
                    "{selected}", "&7Click to use this chip."));
            GuiButton.Builder b = t.withSlot(s.chips()[i]).toBuilder(with(ph, "chip", money(chip),
                            "selected", selected ? g.string(MENU + ".chip-selected", "&a▶ Selected") : ""))
                    .customItem(Icons.of(i < mats.size() ? mats.get(i) : "GOLD_NUGGET", Material.GOLD_NUGGET)).glow(selected);
            if (!locked) b.onClick(e -> {
                bet = chip;
                plugin.rememberBet(viewer, table, bet);
                sound("chip");
                refresh();
            });
            setButton(b.build());
        }
        GuiButton.Builder d = g.template(MENU + ".table", ItemTemplate.of(0, Material.GOLD_INGOT, "&6&lOn the table: &e{total}",
                "&7Chip: &f{chip}", "&7Balance: &f{balance}", "&7Table limits: &f{min} &7- &f{max}", "", "&eClick: custom chip"))
                .withSlot(s.display()).toBuilder(ph);
        if (!locked) d.onClick(e -> customChip());
        setButton(d.build());
        ItemTemplate play = ItemTemplate.of(0, Material.LIME_CONCRETE, "&a&lSPIN", "&7On the table: &e{total}");
        if (locked) playButton(MENU, s.play(), play, this::spin);
        else setButton(g.template(MENU + ".play", play).withSlot(s.play()).toBuilder(ph).onClick(e -> spin()).build());
    }

    private void customChip() {
        close();
        BambooCore.get().chatInput().prompt(plugin, viewer,
                plugin.messages().get("bet.enter-chip", "min", money(settings.minBet()), "max", money(settings.maxBet())),
                text -> {
                    Double v = Numbers.parseDouble(text);
                    if (v == null || v <= 0) plugin.messages().send(viewer, "bet.invalid", "input", text);
                    else bet = Math.min(settings.maxBet(), plugin.bank().normalize(settings.currency(), v));
                    open();
                }, this::open);
    }

    // ------------------------------------------------------------------ wheel

    private ItemStack pocket(int pocket, boolean glow) {
        GuiConfig g = plugin.gui();
        Roulette.Color c = Roulette.color(pocket);
        String key = c.name().toLowerCase(java.util.Locale.ROOT);
        Material m = g.material(MENU + ".pocket." + key, switch (c) {
            case RED -> Material.RED_CONCRETE;
            case BLACK -> Material.BLACK_CONCRETE;
            case GREEN -> Material.LIME_CONCRETE;
        });
        String color = switch (c) {
            case RED -> "&c";
            case BLACK -> "&8";
            case GREEN -> "&a";
        };
        return Icons.named(new ItemStack(m), color + "&l" + Roulette.label(pocket), List.of(), Math.max(1, Math.min(36, pocket)), glow, 0);
    }

    private void drawStrip(boolean highlightCenter) {
        for (int i = 0; i < 9; i++) {
            int p = wheel.pocketAt(position + i - 4);
            put(STRIP_START + i, pocket(p, highlightCenter && i == 4));
        }
    }

    private void drawPointer() {
        GuiConfig g = plugin.gui();
        if (lastPocket >= 0 && !roundRunning()) {
            Roulette.Color c = Roulette.color(lastPocket);
            String colorName = plugin.gui().string(MENU + ".colors." + c.name().toLowerCase(java.util.Locale.ROOT), c.name());
            setButton(g.template(MENU + ".pointer-result", ItemTemplate.of(POINTER, Material.HOPPER, "&f&l{pocket} &7{color}", "&7▼"))
                    .toBuilder("pocket", Roulette.label(lastPocket), "color", colorName).build());
        } else {
            setButton(g.template(MENU + ".pointer", ItemTemplate.of(POINTER, Material.HOPPER, "&e▼")).toBuilder().build());
        }
    }

    private List<String> historyLore() {
        List<String> lore = new ArrayList<>();
        if (history.isEmpty()) lore.add("&8No spins yet");
        for (int p : history) {
            Roulette.Color c = Roulette.color(p);
            lore.add((c == Roulette.Color.RED ? "&c" : c == Roulette.Color.BLACK ? "&8" : "&a") + "● &f" + Roulette.label(p));
        }
        return lore;
    }

    // ------------------------------------------------------------------ spin

    private void spin() {
        if (roundRunning()) return;
        if (!settings.enabled()) {
            plugin.messages().send(viewer, "game.disabled", "game", tableName());
            return;
        }
        if (board.isEmpty()) {
            plugin.messages().send(viewer, "roulette.no-bets");
            sound("error");
            return;
        }
        BetBoard placed = board.copy();
        if (startRound(placed.total()) == null) {
            refresh();
            return;
        }
        int target = wheel.spin(plugin.rng());
        int pocketWon = wheel.pocketAt(target);
        double payout = placed.returnFor(pocketWon);
        showResult = false;
        refresh();

        int n = wheel.size();
        int steps = n + Math.floorMod(target - position, n);
        Timeline t = new Timeline();
        for (int i = 1; i <= steps; i++) {
            double progress = i / (double) steps;
            int delay = progress < 0.5 ? 1 : 1 + (int) Math.round(Math.pow((progress - 0.5) / 0.5, 2) * 6);
            float pitch = 1.9f - 0.9f * (float) progress;
            t.then(delay, () -> {
                position++;
                drawStrip(false);
                sound("tick", pitch);
            });
        }
        t.pause(6).onDone(() -> {
            position = target;
            lastPocket = pocketWon;
            history.add(0, pocketWon);
            if (history.size() > MAX_HISTORY) history.remove(history.size() - 1);
            showResult = true;
            settle(payout);
            if (isWatching()) refresh();
        });
        animate(t);
    }

    // ------------------------------------------------------------------ for the number picker

    double chip() {
        return bet;
    }

    String format(double amount) {
        return money(amount);
    }

    boolean spinning() {
        return roundRunning();
    }
}
