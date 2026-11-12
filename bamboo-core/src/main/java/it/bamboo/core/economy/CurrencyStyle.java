package it.bamboo.core.economy;

import it.bamboo.core.text.Text;
import it.bamboo.core.util.Numbers;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;

/**
 * How a currency is displayed: singular/plural name, a format string and a GUI icon.
 * Loaded from BambooCore's {@code config.yml} under {@code currencies.<id>}.
 */
public record CurrencyStyle(String displayName, String singular, String plural, String format, Material icon) {

    public static CurrencyStyle from(ConfigurationSection section, CurrencyStyle def) {
        if (section == null) return def;
        Material icon = Material.matchMaterial(section.getString("icon", def.icon.name()));
        return new CurrencyStyle(
                section.getString("display-name", def.displayName),
                section.getString("singular", def.singular),
                section.getString("plural", def.plural),
                section.getString("format", def.format),
                icon == null || !icon.isItem() ? def.icon : icon);
    }

    /** {@code format} with {@code {amount}} and {@code {name}} (singular or plural) replaced, colours applied. */
    public String apply(double amount, boolean whole) {
        String num = whole ? Numbers.format(Math.ceil(amount - 1e-9)) : Numbers.format(amount);
        String name = Math.abs(amount - 1) < 1e-9 ? singular : plural;
        return Text.color(Text.apply(format, "amount", num, "name", name, "compact", Numbers.compact(amount)));
    }
}
