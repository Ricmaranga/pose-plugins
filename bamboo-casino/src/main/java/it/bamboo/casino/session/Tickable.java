package it.bamboo.casino.session;

/** Something the {@link Animator} advances once per server tick. */
public interface Tickable {

    /** @return false when done (the animator then drops it) */
    boolean tick();

    /** Jumps to the end right away (menu closed, plugin disabling). Must leave the game settled. */
    void finish();
}
