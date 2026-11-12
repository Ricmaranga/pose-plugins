package it.bamboo.core.gui;

import it.bamboo.core.text.Text;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.List;

/**
 * A GUI item defined in YAML, so every button of every Bamboo plugin can be restyled by admins:
 * <pre>
 * upgrade-button:
 *   slot: 13
 *   material: EXPERIENCE_BOTTLE   # or "head-<base64>" for a textured head
 *   name: "&aUpgrade to level {next_level}"
 *   lore:
 *     - "&7Cost:"
 *     - "{costs}"                  # multi-line placeholders expand into several lines
 *   glow: true
 *   amount: 1
 *   custom-model-data: 0
 * </pre>
 */
public record ItemTemplate(int slot, Material material, String headTexture, String name, List<String> lore,
                           boolean glow, int amount, int customModelData) {

    public ItemTemplate {
        lore = lore == null ? List.of() : List.copyOf(lore);
        material = material == null ? Material.STONE : material;
    }

    public static ItemTemplate of(int slot, Material material, String name, String... lore) {
        return new ItemTemplate(slot, material, null, name, List.of(lore), false, 1, 0);
    }

    /** Reads a template; any missing field falls back to {@code def}. Bad materials are logged by callers via {@link #isValidMaterial}. */
    public static ItemTemplate from(ConfigurationSection s, ItemTemplate def) {
        if (s == null) return def;
        String matText = s.getString("material", def.material.name());
        Material mat = def.material;
        String head = def.headTexture;
        if (matText != null && matText.regionMatches(true, 0, "head-", 0, 5)) {
            mat = Material.PLAYER_HEAD;
            head = matText.substring(5);
        } else if (matText != null) {
            Material parsed = Material.matchMaterial(matText);
            if (parsed != null && parsed.isItem()) {
                mat = parsed;
                head = null;
            }
        }
        List<String> lore = s.isList("lore") ? s.getStringList("lore") : def.lore;
        return new ItemTemplate(
                s.getInt("slot", def.slot), mat, head,
                s.getString("name", def.name), lore,
                s.getBoolean("glow", def.glow),
                s.getInt("amount", def.amount),
                s.getInt("custom-model-data", def.customModelData));
    }

    public static boolean isValidMaterial(ConfigurationSection s) {
        if (s == null || !s.contains("material")) return true;
        String m = s.getString("material", "");
        if (m.regionMatches(true, 0, "head-", 0, 5)) return true;
        Material parsed = Material.matchMaterial(m);
        return parsed != null && parsed.isItem();
    }

    /** Builder with placeholders applied ({@code "key", value} pairs). Add your click handlers and call build(). */
    public GuiButton.Builder toBuilder(Object... placeholders) {
        GuiButton.Builder b = GuiButton.builder().slot(slot).amount(amount).glow(glow);
        if (headTexture != null && !headTexture.isEmpty()) b.skullTexture(headTexture);
        else b.material(material);
        String n = Text.apply(name, placeholders);
        int nl = n.indexOf('\n');
        b.name(nl >= 0 ? n.substring(0, nl) : n);
        b.lore(new ArrayList<>(Text.applyLines(lore, placeholders)));
        if (customModelData != 0) b.customModelData(customModelData);
        return b;
    }

    /** Same template moved to another slot. */
    public ItemTemplate withSlot(int newSlot) {
        return new ItemTemplate(newSlot, material, headTexture, name, lore, glow, amount, customModelData);
    }

    /** Same template with another material (e.g. a spawn egg chosen at runtime). */
    public ItemTemplate withMaterial(Material newMaterial) {
        return new ItemTemplate(slot, newMaterial, null, name, lore, glow, amount, customModelData);
    }
}
