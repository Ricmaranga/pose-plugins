package it.bamboo.casino.live;

/** A menu showing a {@link LiveTable}. The table finds its open views through bbCore's GUI manager. */
public interface LiveView {

    /** The table shown, or null (a bet screen used for a solo game). */
    LiveTable table();

    /** Everything may have changed: the phase, the bets, the countdown. */
    void redraw();

    /** One animation frame: only what moves (the light, the rocket, the sky). */
    void frame();
}
