package it.bamboo.casino.coinflip;

import it.bamboo.casino.BambooCasino;
import it.bamboo.casino.Game;
import it.bamboo.casino.config.CasinoSettings;
import it.bamboo.casino.config.GameSettings;
import it.bamboo.casino.gui.WinFlash;
import it.bamboo.casino.gui.coinflip.CoinflipListMenu;
import it.bamboo.casino.gui.coinflip.FlipMenu;
import it.bamboo.casino.money.Stake;
import it.bamboo.casino.session.Timeline;
import it.bamboo.core.BambooCore;
import it.bamboo.core.gui.BambooGui;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryType;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Player-vs-player coinflips. Creating one takes the creator's bet right away (it sits in the ledger, so a crash
 * refunds it); accepting takes the same amount from the other player and flips. The winner gets both bets minus the
 * house tax. Offers are refunded when they expire, when the creator leaves, and on shutdown. Main thread only.
 */
public final class CoinflipService {

    public static final String TABLE = "coinflip";
    private static final long EXPIRE_CHECK_TICKS = 20L * 30;

    /** An open coinflip waiting for someone to accept it. */
    public record Offer(String id, UUID creator, String creatorName, Stake stake, long created) {
        public double amount() {
            return stake.amount();
        }

        public String currency() {
            return stake.currency();
        }
    }

    /** A coinflip being flipped. {@code creatorWins} is decided before the animation starts. */
    public final class Flip {
        private final Offer offer;
        private final UUID acceptor;
        private final String acceptorName;
        private final Stake acceptorStake;
        private final boolean creatorWins;
        private final Timeline timeline = new Timeline();
        private final List<FlipMenu> viewers = new ArrayList<>();
        private boolean showingCreator = true;
        private boolean done;

        private Flip(Offer offer, Player acceptor, Stake acceptorStake, boolean creatorWins) {
            this.offer = offer;
            this.acceptor = acceptor.getUniqueId();
            this.acceptorName = acceptor.getName();
            this.acceptorStake = acceptorStake;
            this.creatorWins = creatorWins;
        }

        public Offer offer() {
            return offer;
        }

        public UUID acceptor() {
            return acceptor;
        }

        public String acceptorName() {
            return acceptorName;
        }

        public boolean creatorWins() {
            return creatorWins;
        }

        public boolean showingCreator() {
            return showingCreator;
        }

        public boolean done() {
            return done;
        }

        public double pot() {
            return offer.amount() + acceptorStake.amount();
        }

        /** What the winner receives: both bets minus the tax. */
        public double prize() {
            return pot() * (1 - plugin.settings().coinflip().tax());
        }

        public void watch(FlipMenu menu) {
            if (!viewers.contains(menu)) viewers.add(menu);
        }

        private void show(boolean creator) {
            showingCreator = creator;
            for (FlipMenu m : viewers) m.redraw();
        }
    }

    private final BambooCasino plugin;
    private final Map<String, Offer> offers = new LinkedHashMap<>();
    private final List<Flip> flips = new ArrayList<>();
    private int nextId;

    public CoinflipService(BambooCasino plugin) {
        this.plugin = plugin;
    }

    public void start() {
        plugin.tasks().timer(this::expire, EXPIRE_CHECK_TICKS, EXPIRE_CHECK_TICKS);
    }

    public List<Offer> offers() {
        return new ArrayList<>(offers.values());
    }

    public Offer offer(String id) {
        return offers.get(id);
    }

    private GameSettings settings() {
        return plugin.settings().game(Game.COINFLIP);
    }

    // ------------------------------------------------------------------ offers

    public boolean create(Player player, double amount) {
        GameSettings s = settings();
        if (!s.enabled()) {
            plugin.messages().send(player, "game.disabled", "game", plugin.tableName(TABLE));
            return false;
        }
        CasinoSettings.Coinflip rules = plugin.settings().coinflip();
        long mine = offers.values().stream().filter(o -> o.creator().equals(player.getUniqueId())).count();
        if (mine >= rules.maxOpen()) {
            plugin.messages().send(player, "coinflip.too-many", "max", rules.maxOpen());
            return false;
        }
        Stake stake = plugin.bank().take(player, Game.COINFLIP, TABLE, s, amount);
        if (stake == null) return false;
        String id = Integer.toString(++nextId);
        offers.put(id, new Offer(id, player.getUniqueId(), player.getName(), stake, System.currentTimeMillis()));
        String money = plugin.bank().format(stake.currency(), stake.amount());
        plugin.messages().send(player, "coinflip.created", "amount", money);
        if (rules.announceMin() > 0 && stake.amount() >= rules.announceMin()) {
            plugin.bank().broadcast("coinflip.announce", "player", player.getName(), "amount", money);
        }
        refreshLists();
        return true;
    }

    public void cancel(Player player, String id) {
        Offer o = offers.get(id);
        if (o == null || !o.creator().equals(player.getUniqueId())) return;
        offers.remove(id);
        plugin.bank().refund(o.stake());
        plugin.messages().send(player, "coinflip.cancelled", "amount", plugin.bank().format(o.currency(), o.amount()));
        refreshLists();
    }

    public void accept(Player player, String id) {
        Offer o = offers.get(id);
        if (o == null) {
            plugin.messages().send(player, "coinflip.gone");
            refreshLists();
            return;
        }
        if (o.creator().equals(player.getUniqueId())) return;
        if (!settings().enabled()) {
            plugin.messages().send(player, "game.disabled", "game", plugin.tableName(TABLE));
            return;
        }
        // Exactly the creator's amount and currency, whatever the limits say now.
        GameSettings exact = new GameSettings(true, o.currency(), o.amount(), o.amount(), List.of(o.amount()));
        Stake stake = plugin.bank().take(player, Game.COINFLIP, TABLE, exact, o.amount());
        if (stake == null) return;
        offers.remove(id);
        refreshLists();

        Flip flip = new Flip(o, player, stake, plugin.rng().nextBoolean());
        flips.add(flip);
        Player creator = Bukkit.getPlayer(o.creator());
        if (creator != null) {
            plugin.messages().send(creator, "coinflip.accepted", "player", player.getName(),
                    "amount", plugin.bank().format(o.currency(), o.amount()));
            // Don't pull the creator out of another game or a chest: they get the result in chat either way.
            if (isFree(creator)) watch(flip, creator);
        }
        watch(flip, player);
        animate(flip);
    }

    private void watch(Flip flip, Player p) {
        FlipMenu menu = new FlipMenu(plugin, p, flip);
        flip.watch(menu);
        menu.open();
    }

    /** True when the player looks at nothing, or at the coinflip list. */
    private static boolean isFree(Player p) {
        BambooGui<?> open = BambooCore.get().guis().get(p);
        if (open != null) return open instanceof CoinflipListMenu;
        InventoryType type = p.getOpenInventory().getType();
        return type == InventoryType.CRAFTING || type == InventoryType.CREATIVE;
    }

    private void animate(Flip flip) {
        Timeline t = flip.timeline;
        int flipsTotal = 22 + (flip.creatorWins ? 0 : 1); // the last face shown is the winner's
        for (int i = 1; i <= flipsTotal; i++) {
            int delay = i < 10 ? 2 : i < 16 ? 3 : i < 20 ? 5 : 8;
            boolean creatorSide = i % 2 == 0;
            t.then(delay, () -> {
                flip.show(creatorSide);
                for (FlipMenu m : flip.viewers) m.sound("coin");
            });
        }
        t.pause(10).onDone(() -> settle(flip));
        plugin.animator().play(t);
    }

    private void settle(Flip flip) {
        if (flip.done) return;
        flip.done = true;
        flips.remove(flip);
        Stake winner = flip.creatorWins ? flip.offer.stake() : flip.acceptorStake;
        Stake loser = flip.creatorWins ? flip.acceptorStake : flip.offer.stake();
        double prize = flip.prize();
        // Each player's stats count their own bet; the winner's payout is the whole prize.
        double paid = plugin.bank().settle(winner, prize);
        plugin.bank().settle(loser, 0);
        flip.show(flip.creatorWins);
        String amount = plugin.bank().format(winner.currency(), paid);
        String winnerName = winner.playerName(), loserName = loser.playerName();
        Player w = Bukkit.getPlayer(winner.player()), l = Bukkit.getPlayer(loser.player());
        if (w != null) plugin.messages().send(w, "coinflip.won", "amount", amount, "opponent", loserName);
        if (l != null) plugin.messages().send(l, "coinflip.lost", "amount", plugin.bank().format(loser.currency(), loser.amount()), "opponent", winnerName);
        boolean big = winner.amount() > 0 && paid / winner.amount() >= plugin.settings().broadcast().minMultiplier();
        for (FlipMenu m : flip.viewers) {
            boolean won = m.getViewer().getUniqueId().equals(winner.player());
            m.sound(won ? "win" : "lose");
            m.redraw();
            if (won) WinFlash.play(plugin, m, big);
        }
    }

    // ------------------------------------------------------------------ housekeeping

    private void expire() {
        long max = plugin.settings().coinflip().expireMinutes() * 60_000L;
        long now = System.currentTimeMillis();
        boolean changed = false;
        for (Offer o : new ArrayList<>(offers.values())) {
            if (now - o.created() < max) continue;
            offers.remove(o.id());
            plugin.bank().refund(o.stake());
            Player p = Bukkit.getPlayer(o.creator());
            if (p != null) plugin.messages().send(p, "coinflip.expired", "amount", plugin.bank().format(o.currency(), o.amount()));
            changed = true;
        }
        if (changed) refreshLists();
    }

    /** The creator left: their offers are refunded (the money goes to the ledger if they can't receive it now). */
    public void quit(UUID player) {
        boolean changed = offers.values().removeIf(o -> {
            if (!o.creator().equals(player)) return false;
            plugin.bank().refund(o.stake());
            return true;
        });
        if (changed) refreshLists();
    }

    public void shutdown() {
        for (Flip f : new ArrayList<>(flips)) {
            plugin.animator().stop(f.timeline);
            f.timeline.finish();
        }
        for (Offer o : new ArrayList<>(offers.values())) plugin.bank().refund(o.stake());
        offers.clear();
    }

    private void refreshLists() {
        for (CoinflipListMenu m : BambooCore.get().guis().openOfType(CoinflipListMenu.class)) {
            if (m.getPlugin() == plugin) m.refresh();
        }
    }
}
