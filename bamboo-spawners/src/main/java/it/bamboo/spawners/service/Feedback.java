package it.bamboo.spawners.service;

import it.bamboo.spawners.BambooSpawners;
import it.bamboo.spawners.model.AccessRule;
import org.bukkit.entity.Player;

/** Player-facing messages shared by services and menus (denials, status texts). Price lines: {@code gui().costLines}. */
public final class Feedback {

    private final BambooSpawners plugin;

    public Feedback(BambooSpawners plugin) {
        this.plugin = plugin;
    }

    public void denied(Player p, AccessService.Denial denial, AccessRule rule, String unlockId) {
        switch (denial) {
            case DISABLED -> plugin.messages().send(p, "access.disabled");
            case NO_PERMISSION -> plugin.messages().send(p, "access.no-permission", "permission", rule.permission());
            case LOCKED -> plugin.messages().send(p, "access.locked", "unlock", unlockId,
                    "credits", plugin.unlocks().get(p.getUniqueId(), unlockId).credits());
            default -> {
            }
        }
    }

    /** Short status text for an access check result, used in menu lore. */
    public String status(AccessService.Denial denial) {
        return plugin.gui().string("status." + denial.name().toLowerCase(java.util.Locale.ROOT), denial.name());
    }
}
