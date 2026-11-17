package it.bamboo.battlepass.service;

import it.bamboo.battlepass.BambooBattlepass;
import it.bamboo.battlepass.model.Lane;
import it.bamboo.battlepass.model.Pass;
import it.bamboo.battlepass.model.PassProgress;
import it.bamboo.battlepass.model.Reward;
import it.bamboo.battlepass.model.RewardState;
import it.bamboo.core.BambooCore;
import it.bamboo.core.economy.Currency;
import it.bamboo.core.economy.CurrencyRegistry;
import it.bamboo.core.text.Text;
import it.bamboo.core.util.Players;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;

/**
 * Claiming rewards. The claim is written to the player's data <b>before</b> anything is handed out, so fast clicks,
 * lag, closing the menu or a second click can never give a reward twice (same rule as bbSpawners' storage).
 * Main thread only.
 */
public final class RewardService {

    public enum ClaimResult {CLAIMED, NOTHING, LOCKED, PREMIUM_REQUIRED, ALREADY_CLAIMED, CLOSED, UNAVAILABLE}

    /** One reward slot of a pass. */
    public record Slot(int level, Lane lane) {
    }

    private final BambooBattlepass plugin;

    public RewardService(BambooBattlepass plugin) {
        this.plugin = plugin;
    }

    public RewardState state(Pass pass, PassProgress progress, int level, Lane lane, int playerLevel, boolean premium) {
        return RewardState.of(pass.reward(level, lane), level, lane, playerLevel, premium, progress.isClaimed(level, lane));
    }

    /** Every reward the player could claim right now, lowest level first (free before premium). */
    public List<Slot> claimable(Player player, Pass pass) {
        List<Slot> out = new ArrayList<>();
        if (!plugin.passes().isVisible(pass, Instant.now())) return out;
        PassProgress p = plugin.players().get(player.getUniqueId()).progress(pass.id());
        int playerLevel = plugin.progress().progress(pass, p).level();
        boolean premium = plugin.progress().hasPremium(player, pass, p);
        for (int level = 1; level <= playerLevel; level++) {
            for (Lane lane : Lane.values()) {
                if (state(pass, p, level, lane, playerLevel, premium) == RewardState.CLAIMABLE) out.add(new Slot(level, lane));
            }
        }
        return out;
    }

    /** Claims one reward and tells the player what happened. */
    public ClaimResult claim(Player player, Pass pass, int level, Lane lane) {
        Outcome o = tryClaim(player, pass, level, lane);
        var m = plugin.messages();
        switch (o.result) {
            case CLAIMED -> {
                m.send(player, "claim.success", "reward", displayName(pass.reward(level, lane)), "level", level);
                if (o.dropped > 0) m.send(player, "claim.dropped", "count", o.dropped);
            }
            case LOCKED -> m.send(player, "claim.locked", "level", level);
            case PREMIUM_REQUIRED -> m.send(player, "claim.premium-required");
            case ALREADY_CLAIMED -> m.send(player, "claim.already");
            case CLOSED -> m.send(player, "claim.closed", "pass", pass.name());
            case UNAVAILABLE -> m.send(player, "claim.unavailable");
            case NOTHING -> {
            }
        }
        return o.result;
    }

    /** Claims everything claimable; one summary message. */
    public int claimAll(Player player, Pass pass) {
        int count = 0;
        int dropped = 0;
        boolean unavailable = false;
        for (Slot s : claimable(player, pass)) {
            Outcome o = tryClaim(player, pass, s.level(), s.lane());
            if (o.result == ClaimResult.CLAIMED) {
                count++;
                dropped += o.dropped;
            } else if (o.result == ClaimResult.UNAVAILABLE) {
                unavailable = true;
            }
        }
        var m = plugin.messages();
        if (count == 0 && !unavailable) m.send(player, "claim.all-none");
        if (count > 0) m.send(player, "claim.all-success", "count", count);
        if (dropped > 0) m.send(player, "claim.dropped", "count", dropped);
        if (unavailable) m.send(player, "claim.unavailable");
        return count;
    }

    private record Outcome(ClaimResult result, int dropped) {
    }

    private Outcome tryClaim(Player player, Pass pass, int level, Lane lane) {
        if (!plugin.passes().isVisible(pass, Instant.now())) return new Outcome(ClaimResult.CLOSED, 0);
        if (level < 1 || level > pass.levels()) return new Outcome(ClaimResult.NOTHING, 0);
        UUID id = player.getUniqueId();
        PassProgress p = plugin.players().get(id).progress(pass.id());
        int playerLevel = plugin.progress().progress(pass, p).level();
        boolean premium = plugin.progress().hasPremium(player, pass, p);
        switch (state(pass, p, level, lane, playerLevel, premium)) {
            case NONE -> {
                return new Outcome(ClaimResult.NOTHING, 0);
            }
            case CLAIMED -> {
                return new Outcome(ClaimResult.ALREADY_CLAIMED, 0);
            }
            case LOCKED -> {
                return new Outcome(ClaimResult.LOCKED, 0);
            }
            case PREMIUM_REQUIRED -> {
                return new Outcome(ClaimResult.PREMIUM_REQUIRED, 0);
            }
            case CLAIMABLE -> {
                // continue below
            }
        }
        Reward reward = pass.reward(level, lane);
        CurrencyRegistry registry = BambooCore.get().currencies();
        for (String currency : reward.currencies().totals().keySet()) {
            Currency c = registry.get(currency);
            if (c == null || !c.isAvailable()) {
                plugin.getLogger().warning("Pass " + pass.id() + " level " + level + " " + lane.key() + ": currency '"
                        + currency + "' is " + (c == null ? "unknown" : "unavailable") + "; the reward can't be claimed until it works.");
                return new Outcome(ClaimResult.UNAVAILABLE, 0);
            }
        }
        // State first: from here on the reward counts as claimed whatever happens while handing it out.
        p.markClaimed(level, lane);
        plugin.players().save(id);
        int dropped = give(player, pass, level, lane, reward, registry);
        return new Outcome(ClaimResult.CLAIMED, dropped);
    }

    /** @return items dropped on the ground because the inventory was full */
    private int give(Player player, Pass pass, int level, Lane lane, Reward reward, CurrencyRegistry registry) {
        int dropped = 0;
        for (ItemStack item : reward.items()) dropped += Players.giveOrDrop(player, item, item.getAmount());
        for (Map.Entry<String, Double> e : reward.currencies().totals().entrySet()) {
            Currency c = registry.get(e.getKey());
            double amount = c == null ? 0 : c.normalize(e.getValue());
            if (c == null || !c.deposit(player, amount)) {
                plugin.getLogger().severe("Could not give " + e.getValue() + " " + e.getKey() + " to " + player.getName()
                        + " (pass " + pass.id() + " level " + level + " " + lane.key() + "). Give it by hand.");
            }
        }
        for (String command : reward.commands()) {
            String cmd = Text.apply(command, "player", player.getName(), "uuid", player.getUniqueId(),
                    "level", level, "pass", pass.id(), "lane", lane.key());
            try {
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd);
            } catch (RuntimeException ex) {
                plugin.getLogger().log(Level.SEVERE, "Reward command failed: /" + cmd, ex);
            }
        }
        plugin.getLogger().fine(player.getName() + " claimed " + pass.id() + " level " + level + " " + lane.key());
        return dropped;
    }

    // ------------------------------------------------------------------ display

    /** The reward's name, else the first item ("16x Diamond") or currency, else "Reward". Colour codes included. */
    public String displayName(Reward reward) {
        if (reward == null) return "";
        if (reward.name() != null) return reward.name();
        List<ItemStack> items = reward.items();
        if (!items.isEmpty()) return "&f" + itemLine(items.get(0));
        List<String> currencies = reward.currencies().describe(BambooCore.get().currencies());
        if (!currencies.isEmpty()) return "&f" + currencies.get(0);
        return plugin.gui().string("track-menu.unnamed-reward", "&fReward");
    }

    /** Lines listing everything in the reward, formatted with gui.yml {@code content-line}. */
    public List<String> describe(Reward reward) {
        List<String> lines = new ArrayList<>();
        if (reward == null) return lines;
        String format = plugin.gui().string("content-line", "&8 • &f{content}");
        for (ItemStack item : reward.items()) lines.add(Text.apply(format, "content", itemLine(item)));
        for (String c : reward.currencies().describe(BambooCore.get().currencies())) lines.add(Text.apply(format, "content", c));
        return lines;
    }

    /** The icon to show: the custom icon, else the first item, else null (the menu uses its default). */
    public ItemStack icon(Reward reward) {
        if (reward == null) return null;
        ItemStack icon = reward.icon();
        if (icon != null) return icon;
        List<ItemStack> items = reward.items();
        return items.isEmpty() ? null : items.get(0);
    }

    private static String itemLine(ItemStack item) {
        String name = null;
        ItemMeta meta = item.getItemMeta();
        if (meta != null && meta.hasDisplayName()) name = meta.getDisplayName();
        if (name == null) name = Text.prettify(item.getType().name());
        return item.getAmount() + "x " + name;
    }
}
