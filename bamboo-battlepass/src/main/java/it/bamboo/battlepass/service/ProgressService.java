package it.bamboo.battlepass.service;

import it.bamboo.battlepass.BambooBattlepass;
import it.bamboo.battlepass.gui.TrackMenu;
import it.bamboo.battlepass.model.Pass;
import it.bamboo.battlepass.model.PassProgress;
import it.bamboo.battlepass.model.XpCurve;
import it.bamboo.core.BambooCore;
import it.bamboo.core.economy.CurrencyRegistry;
import it.bamboo.core.economy.Transactions;
import it.bamboo.core.util.Numbers;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.time.Instant;
import java.util.UUID;
import java.util.function.Consumer;

/** XP, levels and premium: every change to a player's progress goes through here. Main thread only. */
public final class ProgressService {

    private final BambooBattlepass plugin;

    public ProgressService(BambooBattlepass plugin) {
        this.plugin = plugin;
    }

    public XpCurve.Progress progress(Pass pass, PassProgress p) {
        return pass.curve().progress(p.xp(), pass.levels());
    }

    /** Premium from a purchase/command, or from the pass's premium permission. */
    public boolean hasPremium(Player player, Pass pass, PassProgress p) {
        return p.premium() || player.hasPermission(pass.premiumPermission());
    }

    /** Adds XP (negative removes it); the player is told about new levels if online. */
    public void addXp(UUID id, Pass pass, long amount) {
        change(id, pass, p -> p.addXp(amount));
    }

    public void setXp(UUID id, Pass pass, long xp) {
        change(id, pass, p -> p.setXp(xp));
    }

    /** XP and claims back to zero (premium is kept). */
    public void reset(UUID id, Pass pass) {
        change(id, pass, PassProgress::resetProgress);
    }

    public void setPremium(UUID id, Pass pass, boolean premium) {
        change(id, pass, p -> p.setPremium(premium));
    }

    private void change(UUID id, Pass pass, Consumer<PassProgress> change) {
        int[] levels = new int[2];
        plugin.players().edit(id, data -> {
            PassProgress p = data.progress(pass.id());
            levels[0] = pass.curve().levelFor(p.xp(), pass.levels());
            change.accept(p);
            levels[1] = pass.curve().levelFor(p.xp(), pass.levels());
        });
        Player online = Bukkit.getPlayer(id);
        if (online == null) return;
        if (levels[1] > levels[0]) notifyLevelUp(online, pass, levels[1]);
        refreshOpenMenu(online);
    }

    private void notifyLevelUp(Player player, Pass pass, int level) {
        var m = plugin.messages();
        m.send(player, "level-up.chat", "pass", pass.name(), "level", level, "max_level", pass.levels());
        if (plugin.settings().levelUpTitle()) {
            player.sendTitle(m.get("level-up.title", "pass", pass.name(), "level", level),
                    m.get("level-up.subtitle", "pass", pass.name(), "level", level), 10, 50, 15);
        }
        String sound = plugin.settings().levelUpSound();
        if (!sound.isEmpty()) player.playSound(player.getLocation(), sound, 1f, 1f);
        int ready = plugin.rewards().claimable(player, pass).size();
        if (ready > 0) m.send(player, "level-up.rewards-ready", "count", ready, "pass", pass.name());
    }

    /** Redraws the player's track menu if it is open, so XP and claims update live. */
    public void refreshOpenMenu(Player player) {
        // GuiManager, not getHolder(): with a chest open, getHolder() would snapshot the block.
        if (BambooCore.get().guis().get(player) instanceof TrackMenu menu) menu.refresh();
    }

    /** Buys premium with the pass's price (all-or-nothing payment through bbCore). */
    public void buyPremium(Player player, Pass pass) {
        var m = plugin.messages();
        if (pass.status(Instant.now()) != Pass.Status.ACTIVE) {
            m.send(player, "premium.closed", "pass", pass.name());
            return;
        }
        UUID id = player.getUniqueId();
        PassProgress progress = plugin.players().get(id).progress(pass.id());
        if (hasPremium(player, pass, progress)) {
            m.send(player, "premium.already", "pass", pass.name());
            return;
        }
        if (pass.premiumPrice().isFree()) {
            m.send(player, "premium.not-for-sale", "pass", pass.name());
            return;
        }
        CurrencyRegistry registry = BambooCore.get().currencies();
        Transactions.Result result = Transactions.purchase(player, pass.premiumPrice(), registry, () -> {
            plugin.players().get(id).progress(pass.id()).setPremium(true);
            plugin.players().save(id);
            return true;
        });
        if (!result.ok()) {
            Transactions.notify(player, result, registry);
            return;
        }
        m.send(player, "premium.bought", "pass", pass.name());
        plugin.getLogger().info(player.getName() + " bought premium for pass " + pass.id() + " ("
                + String.join(", ", pass.premiumPrice().describe(registry)) + ").");
    }

    /** "1,234" style number for menus and messages. */
    public static String format(long value) {
        return Numbers.format(value);
    }
}
