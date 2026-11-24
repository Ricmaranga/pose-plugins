package it.bamboo.casino.live;

import it.bamboo.casino.money.Stake;
import it.bamboo.core.item.ItemBuilder;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.UUID;

/** One player's bet in a live round: the money taken (in the ledger until settled) and, for crash, the cash-out. */
public final class LiveBet {

    private final UUID player;
    private final String name;
    private final Stake stake;
    private final ItemStack head;
    private double autoCashOut;
    private double cashedAt;
    private double paid = -1;

    LiveBet(Player player, Stake stake) {
        this.player = player.getUniqueId();
        this.name = player.getName();
        this.stake = stake;
        // Built once: every view shows a copy, so the skin is looked up only once per bet.
        this.head = ItemBuilder.of(Material.PLAYER_HEAD).skullOwner(Bukkit.getOfflinePlayer(this.player)).build();
    }

    public UUID player() {
        return player;
    }

    public String name() {
        return name;
    }

    public Stake stake() {
        return stake;
    }

    /** Everything bet in this round (added bets included). */
    public double amount() {
        return stake.amount();
    }

    /** The player's head (a copy, safe to rename). */
    public ItemStack head() {
        return head.clone();
    }

    /** Crash: the multiplier this bet cashes out at by itself, 0 = off. */
    public double autoCashOut() {
        return autoCashOut;
    }

    void autoCashOut(double multiplier) {
        this.autoCashOut = multiplier;
    }

    /** Crash: the multiplier it was cashed out at, 0 while still in. */
    public double cashedAt() {
        return cashedAt;
    }

    void cashedAt(double multiplier) {
        this.cashedAt = multiplier;
    }

    public boolean settled() {
        return stake.settled();
    }

    /** What was paid back (stake included), or -1 before the bet is settled. */
    public double paid() {
        return paid;
    }

    void paid(double amount) {
        this.paid = amount;
    }
}
