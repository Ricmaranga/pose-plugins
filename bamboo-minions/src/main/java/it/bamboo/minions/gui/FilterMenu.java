package it.bamboo.minions.gui;

import it.bamboo.core.gui.GuiButton;
import it.bamboo.core.gui.GuiConfig;
import it.bamboo.core.gui.ItemTemplate;
import it.bamboo.core.text.Text;
import it.bamboo.minions.BambooMinions;
import it.bamboo.minions.Words;
import it.bamboo.minions.model.Minion;
import it.bamboo.minions.model.MinionType;
import it.bamboo.minions.service.MinionService;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.UUID;

/**
 * A minion's item filter: every item it harvests, kept or thrown away. Thrown-away items are never stored, so they
 * don't fill its storage (what is already stored stays). It always keeps at least one.
 * <pre>
 *  ·  ·  ·  ·  ·  ·  ·  ·  ·
 *  ·  ·  ·  i  ·  i  ·  ·  ·        click: keep / throw away; shift-click: keep only this
 *  back ·  ·  ·  ·  ·  ·  · keep all
 * </pre>
 */
public final class FilterMenu extends MinionsGui {

    public static final String MENU = "filter";
    private static final int BACK = 18, KEEP_ALL = 26;
    /** Where the items go: centred in the middle row. */
    private static final int[][] LAYOUT = {{13}, {12, 14}, {11, 13, 15}, {10, 12, 14, 16}, {11, 12, 13, 14, 15},
            {10, 11, 12, 14, 15, 16}, {10, 11, 12, 13, 14, 15, 16}};

    private final UUID id;

    public FilterMenu(BambooMinions plugin, Player viewer, Minion m) {
        super(plugin, viewer, title(plugin, m), 3);
        this.id = m.id();
    }

    private static String title(BambooMinions plugin, Minion m) {
        MinionType t = plugin.catalog().type(m.type());
        return Text.apply(plugin.gui().string(MENU + ".title", "{name} &8» Filter"), "name", t == null ? m.type() : t.name());
    }

    @Override
    public void onChanged(Minion minion) {
        if (minion == null || minion.id().equals(id)) refresh();
    }

    @Override
    protected void build() {
        Minion m = plugin.registry().get(id);
        MinionType type = m == null ? null : plugin.catalog().type(m.type());
        if (m == null || type == null || !plugin.service().mayManage(viewer, m) || !plugin.service().filterReady(m)) {
            abort(plugin.messages().get("minion.gone"));
            return;
        }
        GuiConfig g = plugin.gui();
        fillEmpty(g.filler(MENU, Material.GRAY_STAINED_GLASS_PANE));
        List<Material> items = MinionService.filterable(type);
        int[] slots = LAYOUT[Math.max(0, Math.min(items.size(), LAYOUT.length) - 1)];
        for (int i = 0; i < Math.min(items.size(), slots.length); i++) {
            Material item = items.get(i);
            boolean thrown = m.isDiscarded(item);
            String path = MENU + (thrown ? ".discarded" : ".kept");
            String name = Text.apply(g.string(path + ".name", thrown ? "&c✘ {item}" : "&a✔ {item}"), "item", Words.name(item));
            List<String> lore = Text.applyLines(g.lines(path + ".lore", thrown
                    ? List.of("&7Thrown away: never stored.", "", "&eClick &7keep it")
                    : List.of("&7Kept.", "", "&eClick &7throw it away", "&eShift-click &7keep only this")), "item", Words.name(item));
            ItemStack icon = item(new ItemStack(item), name, lore, !thrown);
            setButton(GuiButton.builder().customItem(icon).slot(slots[i])
                    .onLeft(e -> plugin.service().filter(viewer, m, item, false))
                    .onRight(e -> plugin.service().filter(viewer, m, item, false))
                    .onShiftLeft(e -> plugin.service().filter(viewer, m, item, true))
                    .onShiftRight(e -> plugin.service().filter(viewer, m, item, true)).build());
        }
        setButton(g.back(MENU, BACK).toBuilder().onClick(e -> navigate(() -> new MinionMenu(plugin, viewer, m))).build());
        if (!m.discarded().isEmpty()) {
            setButton(g.template(MENU + ".keep-all", ItemTemplate.of(KEEP_ALL, Material.LIME_DYE, "&aKeep everything",
                            "&7Turns the filter off.", "", "&eClick"))
                    .toBuilder().onClick(e -> plugin.service().keepAll(viewer, m)).build());
        }
    }
}
