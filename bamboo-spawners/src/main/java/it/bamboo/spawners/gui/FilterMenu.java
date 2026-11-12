package it.bamboo.spawners.gui;

import it.bamboo.core.gui.GuiButton;
import it.bamboo.core.gui.ItemTemplate;
import it.bamboo.core.gui.PaginatedGui;
import it.bamboo.spawners.BambooSpawners;
import it.bamboo.spawners.config.GuiConfig;
import it.bamboo.spawners.model.LootTable;
import it.bamboo.spawners.model.SpawnerData;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Loot filter of one virtual spawner: every drop of its mob (from loot.yml), kept or discarded.
 * Discarded drops are never produced, so they don't fill the storage or the linked chest; XP is never filtered.
 * <p>
 * The spawner stores what is <i>discarded</i>, so a drop added to loot.yml later is kept until the owner turns it off.
 */
public final class FilterMenu extends PaginatedGui<BambooSpawners, Material> implements SpawnerView {

    private static final String MENU = "filter-menu";
    private final SpawnerData data;
    private final int storagePage;

    public FilterMenu(BambooSpawners plugin, Player viewer, SpawnerData data, int storagePage) {
        super(plugin, viewer, plugin.guiConfig().title(MENU, "&8{type} loot filter").replace("{type}", plugin.names().entity(data.type())),
                plugin.guiConfig().rows(MENU, 3), 0);
        this.data = data;
        this.storagePage = storagePage;
    }

    /** The mob's possible drops, in loot.yml order. */
    public static List<Material> drops(BambooSpawners plugin, SpawnerData d) {
        Set<Material> out = new LinkedHashSet<>();
        for (LootTable.Drop drop : plugin.loot().table(d.type()).drops()) out.add(drop.material());
        return new ArrayList<>(out);
    }

    @Override
    public SpawnerData data() {
        return data;
    }

    @Override
    public void refreshView() {
        refresh();
    }

    @Override
    public void closeView() {
        close();
    }

    @Override
    protected List<Material> entries() {
        if (!plugin.registry().isLive(data) || !data.hasVirtualStorage() || !data.hasFilter()) {
            abort(plugin.messages().get("spawner.gone"));
            return List.of();
        }
        return drops(plugin, data);
    }

    @Override
    protected GuiButton entryButton(Material m, int slot) {
        boolean discarded = data.isDiscarded(m);
        Ph ph = Ph.of().put("item", plugin.names().material(m));
        ItemTemplate def = discarded
                ? ItemTemplate.of(slot, m, "&c✘ {item}", "&7Discarded: never produced.", "", "&eClick &7keep it")
                : ItemTemplate.of(slot, m, "&a✔ {item}", "&7Kept.", "", "&eClick &7discard it", "&eShift-click &7keep only this");
        ItemTemplate t = plugin.guiConfig().template(MENU + (discarded ? ".discarded" : ".kept"), def);
        return t.withMaterial(m).withSlot(slot).toBuilder(ph.array())
                .onLeft(e -> toggle(m))
                .onRight(e -> toggle(m))
                .onShiftLeft(e -> keepOnly(m))
                .build();
    }

    @Override
    protected GuiButton emptyButton(int slot) {
        return GuiButton.builder().material(Material.BARRIER).name("&7This mob has no drops").slot(slot).build();
    }

    private void toggle(Material m) {
        data.setDiscarded(m, !data.isDiscarded(m));
        refresh();
    }

    private void keepOnly(Material m) {
        List<Material> others = new ArrayList<>(drops(plugin, data));
        others.remove(m);
        data.setDiscarded(others);
        refresh();
    }

    @Override
    protected void decorate() {
        GuiConfig g = plugin.guiConfig();
        int size = inventory.getSize();
        setButton(g.template(MENU + ".back", ItemTemplate.of(size - 9, Material.ARROW, "&c← Back")).toBuilder()
                .onClick(e -> navigate(() -> new StorageMenu(plugin, viewer, data, storagePage))).build());
        setButton(g.template(MENU + ".keep-all", ItemTemplate.of(size - 1, Material.LIME_DYE, "&aKeep everything",
                        "&7Turns the filter off.", "", "&eClick")).toBuilder()
                .onLeft(e -> {
                    data.setDiscarded(List.of());
                    refresh();
                }).build());
    }
}
