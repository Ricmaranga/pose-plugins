package it.bamboo.spawners.gui.admin;

import it.bamboo.core.BambooCore;
import it.bamboo.core.gui.GuiButton;
import it.bamboo.core.gui.BambooGui;
import it.bamboo.spawners.BambooSpawners;
import it.bamboo.spawners.model.AccessRule;
import it.bamboo.spawners.model.Feature;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** {@code /spawners admin}: entry point of the in-game editor. Requires {@code bbspawners.admin}. */
public final class AdminMenu extends BambooGui<BambooSpawners> {

    public AdminMenu(BambooSpawners plugin, Player viewer) {
        super(plugin, viewer, "&4&lbbSpawners &8• &7Admin", 3);
    }

    @Override
    protected void build() {
        if (!viewer.hasPermission("bbspawners.admin")) {
            abort(plugin.messages().get("command.no-permission"));
            return;
        }
        setButton(GuiButton.builder().material(Material.BOOK).name("&ebbSpawners")
                .lore("&7Spawners: &f" + plugin.registry().size(),
                        "&7Virtual spawners ticking: &f" + plugin.ticker().activeCount(),
                        "&7Holograms: &f" + BambooCore.get().holograms().count(),
                        "&7Level tracks: &f" + plugin.upgrades().tracks().size(),
                        "&7Currencies: &f" + String.join(", ", BambooCore.get().currencies().ids()))
                .slot(4).build());

        setButton(GuiButton.builder().material(Material.EXPERIENCE_BOTTLE).name("&aLevels & upgrades")
                .lore("&7Add/remove levels, edit stats,", "&7availability and costs.", "&7Per-mob level tracks too.", "", "&eClick to open")
                .slot(10).onLeft(e -> navigate(() -> new TrackListMenu(plugin, viewer, 0))).build());

        setButton(GuiButton.builder().material(Material.CHEST_MINECART).name("&aStorage upgrades")
                .lore("&7Extra virtual storage, bought", "&7separately from the level.",
                        "&7Tiers: &f" + plugin.upgrades().maxStorageTier(), "", "&eClick to open")
                .slot(11).onLeft(e -> navigate(() -> new StorageTierListMenu(plugin, viewer, 0))).build());
        setButton(featureButton(Feature.VIRTUAL_STORAGE, Material.ENDER_CHEST, 12));
        setButton(featureButton(Feature.CHEST_LINK, Material.HOPPER, 13));
        setButton(featureButton(Feature.FILTER, Material.COMPARATOR, 15));

        setButton(GuiButton.builder().material(Material.EMERALD).name("&2Shop")
                .lore("&7Add spawners to the shop, set their", "&7level, availability and price.", "", "&eClick to open")
                .slot(14).onLeft(e -> navigate(() -> new ShopAdminMenu(plugin, viewer, 0))).build());

        setButton(GuiButton.builder().material(Material.COMPARATOR).name("&bSettings")
                .lore("&7Stacking, limits, mining, holograms,", "&7explosions, virtual storage...", "", "&eClick to open")
                .slot(16).onLeft(e -> navigate(() -> new SettingsMenu(plugin, viewer))).build());

        setButton(GuiButton.builder().material(Material.CLOCK).name("&eReload files")
                .lore("&7Reloads every YAML file from disk.", "&7Use after editing files by hand.", "", "&eClick to reload")
                .slot(22).onLeft(e -> {
                    plugin.reloadAll();
                    plugin.messages().send(viewer, "admin.reloaded");
                    refresh();
                }).build());
        setButton(GuiButton.closeButton(26));
        fillEmpty(GuiButton.filler(0, Material.BLACK_STAINED_GLASS_PANE));
    }

    private GuiButton featureButton(Feature f, Material icon, int slot) {
        AccessRule r = plugin.upgrades().feature(f);
        return GuiButton.builder().material(icon).name("&d" + f.displayName())
                .lore("&7Enabled: " + (r.enabled() ? "&ayes" : "&cno"),
                        "&7Availability: &f" + r.availability(),
                        "&7Unlock id: &f" + f.key(), "", "&eClick to edit")
                .slot(slot).onLeft(e -> navigate(() -> new FeatureEditMenu(plugin, viewer, f))).build();
    }
}
