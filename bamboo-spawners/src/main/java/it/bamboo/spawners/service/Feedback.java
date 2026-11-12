package it.bamboo.spawners.service;

import it.bamboo.core.BambooCore;
import it.bamboo.core.economy.Price;
import it.bamboo.spawners.BambooSpawners;
import it.bamboo.spawners.model.AccessRule;
import org.bukkit.entity.Player;

import java.util.List;

/** Player-facing messages shared by services and menus (denials, price lines). */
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

    /** One line per cost (already formatted by the currency), or the "free" text. */
    public String costLines(Price price) {
        if (price.isFree()) return BambooCore.get().messages().get("economy.free");
        List<String> parts = price.describe(BambooCore.get().currencies());
        String format = plugin.guiConfig().string("cost-line", "&8 • &f{cost}");
        StringBuilder sb = new StringBuilder();
        for (String part : parts) {
            if (!sb.isEmpty()) sb.append('\n');
            sb.append(format.replace("{cost}", part));
        }
        return sb.toString();
    }

    /** Short status text for an access check result, used in menu lore. */
    public String status(AccessService.Denial denial) {
        return plugin.guiConfig().string("status." + denial.name().toLowerCase(java.util.Locale.ROOT), denial.name());
    }
}
