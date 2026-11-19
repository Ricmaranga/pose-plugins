package it.bamboo.casino.money;

import it.bamboo.casino.Game;

import java.util.UUID;

/**
 * Money taken from a player for one round, from the moment it is withdrawn until the round is settled.
 * Every open stake is in the {@link Ledger}, so a server crash mid-round refunds it.
 */
public final class Stake {

    private final String id;
    private final UUID player;
    private final String playerName;
    private final Game game;
    /** Stats key: the game id, or {@code slots:<machine>}. */
    private final String table;
    private final String currency;
    private double amount;
    private boolean settled;

    Stake(String id, UUID player, String playerName, Game game, String table, String currency, double amount) {
        this.id = id;
        this.player = player;
        this.playerName = playerName;
        this.game = game;
        this.table = table;
        this.currency = currency;
        this.amount = amount;
    }

    public String id() {
        return id;
    }

    public UUID player() {
        return player;
    }

    public String playerName() {
        return playerName;
    }

    public Game game() {
        return game;
    }

    public String table() {
        return table;
    }

    public String currency() {
        return currency;
    }

    /** Everything taken so far (doubles and splits included). */
    public double amount() {
        return amount;
    }

    public boolean settled() {
        return settled;
    }

    void add(double extra) {
        amount += extra;
    }

    void markSettled() {
        settled = true;
    }
}
