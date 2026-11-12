package it.bamboo.spawners.model;

import it.bamboo.core.economy.Price;
import org.bukkit.configuration.ConfigurationSection;

/**
 * The fully customizable "who can get this and what does it cost" rule, shared by level upgrades,
 * features (virtual storage, chest link) and shop entries.
 * <pre>
 * enabled: true
 * availability: LOCKED        # EVERYONE | PERMISSION | LOCKED
 * permission: ""              # used when availability = PERMISSION
 * unlock-scope: PLAYER        # PLAYER | CREDIT, used when availability = LOCKED
 * costs:                      # in-game costs, any currency; [] = free
 *   - currency: vault
 *     amount: 5000
 * </pre>
 */
public record AccessRule(boolean enabled, Availability availability, String permission, UnlockScope scope, Price price) {

    public static final AccessRule OPEN = new AccessRule(true, Availability.EVERYONE, "", UnlockScope.PLAYER, Price.FREE);

    public AccessRule {
        availability = availability == null ? Availability.EVERYONE : availability;
        permission = permission == null ? "" : permission.trim();
        scope = scope == null ? UnlockScope.PLAYER : scope;
        price = price == null ? Price.FREE : price;
    }

    public static AccessRule load(ConfigurationSection s, AccessRule def) {
        if (s == null) return def;
        return new AccessRule(
                s.getBoolean("enabled", def.enabled),
                Availability.parse(s.getString("availability"), def.availability),
                s.getString("permission", def.permission),
                UnlockScope.parse(s.getString("unlock-scope"), def.scope),
                s.contains("costs") ? Price.fromConfig(s.get("costs")) : def.price);
    }

    public void save(ConfigurationSection s) {
        s.set("enabled", enabled);
        s.set("availability", availability.name());
        s.set("permission", permission);
        s.set("unlock-scope", scope.name());
        s.set("costs", price.toConfig());
    }

    public AccessRule withEnabled(boolean v) {
        return new AccessRule(v, availability, permission, scope, price);
    }

    public AccessRule withAvailability(Availability v) {
        return new AccessRule(enabled, v, permission, scope, price);
    }

    public AccessRule withPermission(String v) {
        return new AccessRule(enabled, availability, v, scope, price);
    }

    public AccessRule withScope(UnlockScope v) {
        return new AccessRule(enabled, availability, permission, v, price);
    }

    public AccessRule withPrice(Price v) {
        return new AccessRule(enabled, availability, permission, scope, v);
    }
}
