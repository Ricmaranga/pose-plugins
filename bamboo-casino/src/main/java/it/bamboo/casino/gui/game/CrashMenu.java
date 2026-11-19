package it.bamboo.casino.gui.game;

import it.bamboo.casino.BambooCasino;
import it.bamboo.casino.Game;
import it.bamboo.casino.config.CasinoSettings;
import it.bamboo.casino.config.GuiConfig;
import it.bamboo.casino.engine.crash.CrashMath;
import it.bamboo.casino.gui.GameMenu;
import it.bamboo.casino.gui.Icons;
import it.bamboo.casino.session.Tickable;
import it.bamboo.core.BambooCore;
import it.bamboo.core.gui.GuiButton;
import it.bamboo.core.gui.ItemTemplate;
import it.bamboo.core.util.Numbers;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Crash: a rocket climbs and the multiplier grows until it explodes at a point drawn before take-off. Cash out before
 * that to win bet x multiplier. Closing the menu mid-flight cashes out at the current multiplier.
 * <pre>
 *  rows 0-4   the sky, scrolling down faster and faster; [multiplier] on top, the rocket in the middle
 *  row 5      bet bar · auto cash-out · START / CASH OUT
 * </pre>
 */
public final class CrashMenu extends GameMenu {

    public static final String MENU = "crash-menu";
    private static final int DISPLAY = 4;
    private static final int ROCKET = 31;
    private static final int FLAME = 40;
    private static final int AUTO = 52;
    private static final int SKY_ROWS = 5;

    private final boolean[][] stars = new boolean[SKY_ROWS][9];
    private Flight flight;
    /** Auto cash-out target, 0 = off. */
    private double auto;
    private double lastMultiplier = 1;
    private String lastResult = "";

    public CrashMenu(BambooCasino plugin, Player viewer) {
        super(plugin, viewer, Game.CRASH, Game.CRASH.id(), plugin.settings().game(Game.CRASH), title(plugin, MENU, "&8Crash"), 6);
        ThreadLocalRandom r = ThreadLocalRandom.current();
        for (boolean[] row : stars) for (int c = 0; c < 9; c++) row[c] = r.nextInt(7) == 0;
    }

    @Override
    protected void build() {
        fillEmpty(GuiButton.filler(0, filler(MENU, Material.BLACK_STAINED_GLASS_PANE)));
        drawSky();
        drawRocket(flight == null && lastResult.equals("crashed"), false);
        drawDisplay();
        drawBetBar(BOTTOM_BAR);
        drawAuto();
        drawPlay();
    }

    // ------------------------------------------------------------------ drawing

    private double multiplier() {
        return flight == null ? lastMultiplier : flight.multiplier;
    }

    private Material skyFor(double m, boolean crashed) {
        GuiConfig g = plugin.gui();
        if (crashed) return g.material(MENU + ".sky.crashed", Material.RED_STAINED_GLASS_PANE);
        if (m < 1.5) return g.material(MENU + ".sky.low", Material.LIGHT_BLUE_STAINED_GLASS_PANE);
        if (m < 3) return g.material(MENU + ".sky.mid", Material.BLUE_STAINED_GLASS_PANE);
        if (m < 10) return g.material(MENU + ".sky.high", Material.PURPLE_STAINED_GLASS_PANE);
        return g.material(MENU + ".sky.space", Material.BLACK_STAINED_GLASS_PANE);
    }

    private void drawSky() {
        boolean crashed = flight == null && lastResult.equals("crashed");
        double m = multiplier();
        ItemStack sky = Icons.pane(skyFor(m, crashed));
        ItemStack star = Icons.pane(m < 3 ? Material.WHITE_STAINED_GLASS_PANE : plugin.gui().material(MENU + ".star", Material.GLOWSTONE_DUST));
        for (int row = 0; row < SKY_ROWS; row++) {
            for (int c = 0; c < 9; c++) {
                int slot = row * 9 + c;
                if (slot == DISPLAY || slot == ROCKET || slot == FLAME) continue;
                put(slot, stars[row][c] && !crashed ? star : sky);
            }
        }
    }

    private void scrollSky() {
        for (int row = SKY_ROWS - 1; row > 0; row--) stars[row] = stars[row - 1].clone();
        ThreadLocalRandom r = ThreadLocalRandom.current();
        boolean[] top = new boolean[9];
        for (int c = 0; c < 9; c++) top[c] = r.nextInt(6) == 0;
        stars[0] = top;
    }

    private void drawRocket(boolean crashed, boolean flameAlt) {
        GuiConfig g = plugin.gui();
        String m = times(multiplier());
        if (crashed) {
            put(ROCKET, Icons.named(new ItemStack(g.material(MENU + ".explosion", Material.FIRE_CHARGE)),
                    g.string(MENU + ".exploded-name", "&c&lBOOM! &7{multiplier}").replace("{multiplier}", m), List.of()));
            put(FLAME, Icons.pane(Material.ORANGE_STAINED_GLASS_PANE));
            return;
        }
        put(ROCKET, Icons.named(new ItemStack(g.material(MENU + ".rocket", Material.FIREWORK_ROCKET)), "&f&l" + m, List.of()));
        boolean flying = flight != null && !flight.over;
        put(FLAME, flying ? Icons.pane(flameAlt ? Material.BLAZE_POWDER : Material.ORANGE_STAINED_GLASS_PANE)
                : Icons.pane(skyFor(multiplier(), false)));
    }

    private void drawDisplay() {
        GuiConfig g = plugin.gui();
        double m = multiplier();
        Object[] ph = with(betPlaceholders(), "multiplier", times(m),
                "cashout", stake == null ? "-" : money(stake.amount() * m), "result", lastResult(m));
        ItemTemplate t;
        if (flight != null && !flight.over) {
            t = g.template(MENU + ".display-flying", ItemTemplate.of(0, Material.GOLD_INGOT, "&a&l{multiplier}", "&7Cash out now: &f{cashout}"));
        } else if (!lastResult.isEmpty()) {
            t = g.template(MENU + ".display-result", ItemTemplate.of(0, Material.GOLD_INGOT, "{result}"));
        } else {
            t = g.template(MENU + ".display-idle", ItemTemplate.of(0, Material.GOLD_INGOT, "&e&lCrash",
                    "&7The multiplier climbs until the", "&7rocket explodes. Cash out in time", "&7to win bet x multiplier.", "",
                    "&7Close the menu = cash out."));
        }
        int amount = (int) Math.max(1, Math.min(64, Math.floor(m)));
        setButton(t.withSlot(DISPLAY).toBuilder(ph).amount(amount).glow(flight != null && !flight.over).build());
    }

    private String lastResult(double m) {
        GuiConfig g = plugin.gui();
        return switch (lastResult) {
            case "crashed" -> g.string(MENU + ".result-crashed", "&c&lCrashed at {multiplier}").replace("{multiplier}", times(m));
            case "cashed" -> g.string(MENU + ".result-cashed", "&a&lCashed out at {cashed}! &7(crashed at {crash})")
                    .replace("{cashed}", times(cashedAt)).replace("{crash}", times(crashedAt));
            default -> "";
        };
    }

    private double cashedAt, crashedAt;

    private void drawAuto() {
        GuiConfig g = plugin.gui();
        GuiButton.Builder b = g.template(MENU + ".auto", ItemTemplate.of(AUTO, Material.REPEATER, "&bAuto cash out: &f{auto}",
                "&7Cash out by itself at this", "&7multiplier.", "", "&eClick: set &7· &eRight-click: off"))
                .toBuilder("auto", auto <= 0 ? g.string(MENU + ".auto-off", "off") : times(auto)).glow(auto > 0);
        if (flight == null) b.onLeft(e -> promptAuto()).onRight(e -> {
            auto = 0;
            refresh();
        });
        setButton(b.build());
    }

    private void drawPlay() {
        GuiConfig g = plugin.gui();
        if (flight != null && !flight.over && !flight.cashedOut) {
            setButton(g.template(MENU + ".cashout", ItemTemplate.of(BOTTOM_BAR.play(), Material.EMERALD_BLOCK, "&a&lCASH OUT",
                            "&7Take &f{cashout} &7now."))
                    .toBuilder("cashout", money(stake == null ? 0 : stake.amount() * flight.multiplier)).glow(true)
                    .onClick(e -> {
                        Flight f = flight; // may have crashed between the last frame and this click
                        if (f != null) f.cashOut();
                    }).build());
        } else {
            playButton(MENU, BOTTOM_BAR.play(), ItemTemplate.of(0, Material.LIME_CONCRETE, "&a&lLAUNCH", "&7Bet: &e{bet}"), this::launch);
        }
    }

    private void promptAuto() {
        close();
        BambooCore.get().chatInput().prompt(plugin, viewer, plugin.messages().get("crash.enter-auto"), text -> {
            Double v = Numbers.parseDouble(text.replace("x", "").replace("X", ""));
            if (v == null || v < 1.01) plugin.messages().send(viewer, "crash.invalid-auto", "input", text);
            else auto = Math.floor(Math.min(v, plugin.settings().crash().maxMultiplier()) * 100) / 100;
            open();
        }, this::open);
    }

    // ------------------------------------------------------------------ the flight

    private void launch() {
        if (roundRunning() || flight != null) return;
        if (!settings.enabled()) {
            plugin.messages().send(viewer, "game.disabled", "game", tableName());
            return;
        }
        if (startRound(bet) == null) {
            refresh();
            return;
        }
        CasinoSettings.Crash rules = plugin.settings().crash();
        flight = new Flight(CrashMath.crashPoint(rules.houseEdge(), rules.maxMultiplier(), plugin.rng()), rules, auto);
        lastResult = "";
        refresh();
        animate(flight);
    }

    private final class Flight implements Tickable {
        private final double crash;
        private final CasinoSettings.Crash rules;
        private final double autoTarget;
        private long ticks;
        private double multiplier = 1;
        private boolean cashedOut;
        private boolean over;
        private int frame;

        Flight(double crash, CasinoSettings.Crash rules, double autoTarget) {
            this.crash = crash;
            this.rules = rules;
            this.autoTarget = autoTarget;
        }

        @Override
        public boolean tick() {
            if (over) return false;
            ticks++;
            if (crash <= 1.0) { // the instant crash: nobody can cash out
                explode();
                return false;
            }
            double m = CrashMath.multiplierAt(ticks, rules.speed());
            if (autoTarget > 0 && m >= autoTarget && autoTarget <= crash) {
                multiplier = autoTarget;
                cashOut();
                return false;
            }
            if (crash >= rules.maxMultiplier() && m >= rules.maxMultiplier()) {
                multiplier = rules.maxMultiplier();
                cashOut();
                return false;
            }
            if (m > crash) {
                multiplier = crash;
                explode();
                return false;
            }
            multiplier = m;
            int every = (int) Math.max(1, 6 - Math.floor(Math.log(m) / Math.log(2) * 2));
            if (ticks % every == 0) {
                scrollSky();
                drawSky();
                frame++;
            }
            if (ticks % 2 == 0) {
                drawRocket(false, frame % 2 == 0);
                drawDisplay();
                drawPlay();
            }
            if (ticks % 10 == 0) sound("tick", (float) Math.min(2, 0.8 + Math.log(m)));
            return true;
        }

        /** Takes the current multiplier (button, auto target, menu closed). */
        void cashOut() {
            if (over || cashedOut || stake == null) return;
            cashedOut = true;
            over = true;
            plugin.animator().stop(this);
            cashedAt = multiplier;
            crashedAt = crash;
            lastMultiplier = multiplier;
            lastResult = "cashed";
            flight = null;
            sound("cashout");
            settle(stake.amount() * cashedAt);
            if (isWatching()) refresh();
        }

        private void explode() {
            over = true;
            lastMultiplier = Math.max(1, crash);
            crashedAt = crash;
            lastResult = "crashed";
            flight = null;
            sound("crash");
            settle(0);
            if (isWatching()) refresh();
        }

        /** Menu closed or plugin disabling: cash out now (an instant-crash round is lost as it would be anyway). */
        @Override
        public void finish() {
            if (over) return;
            if (crash <= 1.0) explode();
            else cashOut();
        }
    }
}
