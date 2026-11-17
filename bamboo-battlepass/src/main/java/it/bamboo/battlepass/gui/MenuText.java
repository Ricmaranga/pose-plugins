package it.bamboo.battlepass.gui;

import it.bamboo.battlepass.BambooBattlepass;
import it.bamboo.battlepass.model.Pass;
import it.bamboo.core.util.Durations;

import java.time.Duration;
import java.time.Instant;
import java.util.Locale;

/** Texts shared by the player menus, all taken from gui.yml. */
final class MenuText {

    private MenuText() {
    }

    /** {@code status.<active|upcoming|ended|disabled>} from gui.yml. */
    static String status(BambooBattlepass plugin, Pass pass, Instant now) {
        Pass.Status s = pass.status(now);
        return plugin.gui().string("status." + s.name().toLowerCase(Locale.ROOT), s.name());
    }

    /** "12d 4h 3m", or gui.yml {@code no-end} for passes without an end date. */
    static String timeLeft(BambooBattlepass plugin, Pass pass, Instant now) {
        Duration left = pass.timeLeft(now);
        return left == null ? plugin.gui().string("no-end", "&fno end date") : Durations.formatSeconds(left.toSeconds());
    }
}
