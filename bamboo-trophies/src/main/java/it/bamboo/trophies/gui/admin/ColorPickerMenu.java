package it.bamboo.trophies.gui.admin;

import it.bamboo.core.gui.BambooGui;
import it.bamboo.core.gui.GuiButton;
import it.bamboo.trophies.BambooTrophies;
import it.bamboo.trophies.model.Trophy;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.List;

/** Particle colour of a trophy's placement effect: presets or a typed R,G,B. */
public final class ColorPickerMenu extends BambooGui<BambooTrophies> {

    private record Preset(String name, Material icon, Color color) {
    }

    private static final List<Preset> PRESETS = List.of(
            new Preset("&cRed", Material.RED_WOOL, Color.RED),
            new Preset("&6Orange", Material.ORANGE_WOOL, Color.ORANGE),
            new Preset("&eYellow", Material.YELLOW_WOOL, Color.YELLOW),
            new Preset("&aLime", Material.LIME_WOOL, Color.LIME),
            new Preset("&2Green", Material.GREEN_WOOL, Color.GREEN),
            new Preset("&bCyan", Material.CYAN_WOOL, Color.fromRGB(0, 255, 255)),
            new Preset("&3Light Blue", Material.LIGHT_BLUE_WOOL, Color.fromRGB(85, 170, 255)),
            new Preset("&9Blue", Material.BLUE_WOOL, Color.BLUE),
            new Preset("&5Purple", Material.PURPLE_WOOL, Color.PURPLE),
            new Preset("&dMagenta", Material.MAGENTA_WOOL, Color.fromRGB(255, 85, 255)),
            new Preset("&dPink", Material.PINK_WOOL, Color.fromRGB(255, 170, 200)),
            new Preset("&fWhite", Material.WHITE_WOOL, Color.WHITE),
            new Preset("&7Light Gray", Material.LIGHT_GRAY_WOOL, Color.fromRGB(170, 170, 170)),
            new Preset("&8Gray", Material.GRAY_WOOL, Color.GRAY),
            new Preset("&8&lBlack", Material.BLACK_WOOL, Color.BLACK),
            new Preset("&6&lGold", Material.GOLD_BLOCK, Color.fromRGB(255, 215, 0)));

    private final String trophyId;

    public ColorPickerMenu(BambooTrophies plugin, Player viewer, String trophyId) {
        super(plugin, viewer, "&4&lPick Particle Color", 4);
        this.trophyId = trophyId;
    }

    @Override
    protected void build() {
        for (int i = 0; i < PRESETS.size(); i++) {
            Preset p = PRESETS.get(i);
            setButton(GuiButton.builder().material(p.icon()).name(p.name())
                    .lore("&7R=" + p.color().getRed() + " G=" + p.color().getGreen() + " B=" + p.color().getBlue(), "&a▶ Click to select")
                    .slot(i).onClick(e -> {
                        apply(p.color());
                        navigate(this::editor);
                    }).build());
        }
        setButton(GuiButton.builder().material(Material.COMMAND_BLOCK).name("&eCustom RGB")
                .lore("&7Enter a custom color as R,G,B", "&7Example: &f255,128,0").slot(22)
                .onClick(e -> {
                    close();
                    Prompts.ask(plugin, viewer, "admin.enter-rgb", input -> {
                        Color c = parseRgb(input);
                        if (c == null) {
                            plugin.messages().send(viewer, "admin.invalid-rgb");
                            new ColorPickerMenu(plugin, viewer, trophyId).open();
                            return;
                        }
                        apply(c);
                        editor().open();
                    }, () -> new ColorPickerMenu(plugin, viewer, trophyId).open());
                }).build());
        setButton(GuiButton.backButton(27, e -> navigate(this::editor)));
        setButton(GuiButton.closeButton(31));
        fillEmpty(GuiButton.filler(0, Material.BLACK_STAINED_GLASS_PANE));
    }

    private TrophyEditorMenu editor() {
        return new TrophyEditorMenu(plugin, viewer, trophyId);
    }

    private void apply(Color color) {
        Trophy t = plugin.trophies().get(trophyId);
        if (t == null) return;
        t.setParticleColor(color);
        plugin.trophies().changed(t);
        plugin.messages().send(viewer, "admin.color-set", "r", color.getRed(), "g", color.getGreen(), "b", color.getBlue());
    }

    /** "255,128,0" (spaces allowed, values clamped to 0-255); null if malformed. */
    static Color parseRgb(String input) {
        String[] parts = input.split(",");
        if (parts.length != 3) return null;
        try {
            int[] v = new int[3];
            for (int i = 0; i < 3; i++) v[i] = Math.max(0, Math.min(255, Integer.parseInt(parts[i].trim())));
            return Color.fromRGB(v[0], v[1], v[2]);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
