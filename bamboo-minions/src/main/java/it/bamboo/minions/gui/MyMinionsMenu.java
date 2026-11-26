package it.bamboo.minions.gui;

import it.bamboo.core.gui.ConfirmGui;
import it.bamboo.core.gui.GuiButton;
import it.bamboo.core.gui.GuiConfig;
import it.bamboo.core.gui.ItemTemplate;
import it.bamboo.core.text.Text;
import it.bamboo.core.util.Numbers;
import it.bamboo.minions.BambooMinions;
import it.bamboo.minions.Roman;
import it.bamboo.minions.model.Minion;
import it.bamboo.minions.model.MinionType;
import it.bamboo.minions.service.MinionService;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * {@code /minions}: every minion a player owns, wherever it is, with what it holds (minions far away are brought up
 * to date when the list opens). Their auto-sell money can be taken from here; the storage only at the minion.
 * <pre>
 *  ·  ·  ·  · [you] ·  ·  ·  ·
 *  ·  m  m  m  m  m  m  m  ·
 *  ·  m  m  m  m  m  m  m  ·        28 per page
 *  ·  m  m  m  m  m  m  m  ·
 *  ·  m  m  m  m  m  m  m  ·
 *  close ·  · prev [money] next ·  · shop
 * </pre>
 */
public final class MyMinionsMenu extends MinionsGui {

    public static final String MENU = "list";
    private static final int[] SLOTS = {10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25,
            28, 29, 30, 31, 32, 33, 34, 37, 38, 39, 40, 41, 42, 43};
    private static final int HEADER = 4, CLOSE = 45, PREV = 48, CLAIM = 49, NEXT = 50, SHOP = 53;

    private final UUID owner;
    private final String ownerName;
    private int page;

    public MyMinionsMenu(BambooMinions plugin, Player viewer, UUID owner, String ownerName) {
        super(plugin, viewer, Text.apply(plugin.gui().string(viewer.getUniqueId().equals(owner) ? MENU + ".title" : MENU + ".title-other",
                viewer.getUniqueId().equals(owner) ? "&8Your minions" : "&8{player}'s minions"), "player", ownerName), 6);
        this.owner = owner;
        this.ownerName = ownerName;
    }

    @Override
    public void onChanged(Minion minion) {
        if (minion == null || minion.owner().equals(owner)) refresh();
    }

    @Override
    protected void build() {
        GuiConfig g = plugin.gui();
        MinionService service = plugin.service();
        fillEmpty(g.filler(MENU, Material.BLACK_STAINED_GLASS_PANE));
        List<Minion> minions = plugin.registry().owned(owner);
        double earnings = 0;
        for (Minion m : minions) {
            if (!plugin.registry().isActive(m)) service.advance(m, true); // far away: farmed since it was last seen
            earnings += m.earnings();
        }
        boolean self = viewer.getUniqueId().equals(owner);
        Player ownerOnline = Bukkit.getPlayer(owner);
        int limit = ownerOnline == null ? -1 : service.limit(ownerOnline);
        setButton(g.template(MENU + ".header", ItemTemplate.of(HEADER, Material.PLAYER_HEAD, "&a&l{player}'s minions",
                        "&7Placed: &f{count}&7/&f{limit}", "&7Auto-sell money not paid yet: &f{money}"))
                .toBuilder("player", ownerName, "count", minions.size(),
                        "limit", limit < 0 ? "?" : limit == Integer.MAX_VALUE ? "∞" : limit, "money", service.money(earnings))
                .skullOwner(Bukkit.getOfflinePlayer(owner)).build());

        int pages = Math.max(1, (minions.size() + SLOTS.length - 1) / SLOTS.length);
        page = Math.max(0, Math.min(page, pages - 1));
        for (int i = 0; i < SLOTS.length; i++) {
            int index = page * SLOTS.length + i;
            if (index >= minions.size()) break;
            draw(minions.get(index), SLOTS[i]);
        }
        if (minions.isEmpty()) {
            put(22, item(Material.WHEAT_SEEDS, g.string(MENU + ".empty", "&7No minions yet."),
                    g.lines(MENU + ".empty-lore", List.of("&7Buy one in &f/minions shop&7.")), false));
        }

        setButton(g.close(MENU, CLOSE).toBuilder().onClick(e -> close()).build());
        if (page > 0) {
            setButton(g.template(MENU + ".previous", ItemTemplate.of(PREV, Material.ARROW, "&e← Previous page")).withSlot(PREV)
                    .toBuilder().onClick(e -> {
                        page--;
                        refresh();
                    }).build());
        }
        if (page < pages - 1) {
            setButton(g.template(MENU + ".next", ItemTemplate.of(NEXT, Material.ARROW, "&eNext page →")).withSlot(NEXT)
                    .toBuilder().onClick(e -> {
                        page++;
                        refresh();
                    }).build());
        }
        if (self && earnings > 0) {
            setButton(g.template(MENU + ".claim", ItemTemplate.of(CLAIM, Material.EMERALD, "&a&lTake {money}",
                            "&7What auto-sell made and", "&7hasn't been paid yet."))
                    .toBuilder("money", service.money(earnings)).glow(true).onClick(e -> {
                        if (service.payEarnings(viewer, plugin.registry().owned(owner), "earnings.claimed") <= 0) {
                            plugin.messages().send(viewer, "earnings.nothing");
                        }
                        refresh();
                    }).build());
        }
        if (self && plugin.shopHasTypes() && viewer.hasPermission(BambooMinions.SHOP)) {
            setButton(g.template(MENU + ".shop", ItemTemplate.of(SHOP, Material.EMERALD_BLOCK, "&a&lMinion shop", "&7Buy more minions."))
                    .toBuilder().onClick(e -> navigate(() -> new ShopMenu(plugin, viewer))).build());
        }
    }

    /** Admins: delete a minion for good (also one nobody can reach, e.g. of a type that was removed). */
    private void confirmDelete(Minion m, String name) {
        GuiConfig g = plugin.gui();
        List<String> lore = Text.applyLines(g.lines(MENU + ".delete-confirm.lore", List.of(
                        "&7{name} &7of &f{owner}", "&7at &f{where}", "&cIts storage and unpaid money are lost.")),
                "name", name, "owner", m.ownerName(), "where", m.pos().describe());
        navigate(() -> new ConfirmGui(plugin, viewer, g.string(MENU + ".delete-confirm.title", "&8Delete this minion?"), lore,
                () -> {
                    if (plugin.registry().get(m.id()) == m) {
                        plugin.service().remove(m);
                        plugin.messages().send(viewer, "remove.done", "name", name, "owner", m.ownerName(), "where", m.pos().describe());
                        plugin.service().tellRemoved(m.owner(), viewer, 1);
                    }
                    new MyMinionsMenu(plugin, viewer, owner, ownerName).open();
                },
                () -> new MyMinionsMenu(plugin, viewer, owner, ownerName).open()));
    }

    private void draw(Minion m, int slot) {
        GuiConfig g = plugin.gui();
        MinionService service = plugin.service();
        MinionType type = plugin.catalog().type(m.type());
        World w = m.pos().bukkitWorld();
        List<String> lore = new ArrayList<>(Text.applyLines(g.lines(MENU + ".minion.lore", List.of(
                        "&7At &f{world} {x}, {y}, {z}",
                        "&7Storage: &f{stored}&7/&f{capacity}",
                        "{status}")),
                "world", w == null ? "?" : w.getName(), "x", m.pos().x(), "y", m.pos().y(), "z", m.pos().z(),
                "stored", Numbers.format(m.storage().total()), "capacity", Numbers.format(service.capacity(m)),
                "status", service.statusText(m)));
        if (m.earnings() > 0) {
            lore.add(Text.apply(g.string(MENU + ".minion.earnings", "&7Auto-sell money: &f{money}"), "money", service.money(m.earnings())));
        }
        if (admin()) {
            lore.add("");
            if (w != null) lore.addAll(g.lines(MENU + ".minion.teleport", List.of("&eClick to go there")));
            lore.addAll(g.lines(MENU + ".minion.delete", List.of("&cShift-right-click to delete it")));
        }
        String name = Text.apply(g.string(MENU + ".minion.name", "{name} &8[&f{tier}&8]"),
                "name", type == null ? m.type() : type.name(), "tier", Roman.of(m.tier()));
        GuiButton.Builder b = GuiButton.builder().customItem(item(type == null ? Material.BARRIER : type.icon(), name, lore,
                m.fuelBonusAt(System.currentTimeMillis()) > 0)).slot(slot);
        if (admin() && w != null) {
            b.onClick(e -> {
                close();
                viewer.teleport(new Location(w, m.pos().x() + 0.5, m.pos().y(), m.pos().z() + 1.5));
            });
        }
        if (admin()) b.onShiftRight(e -> confirmDelete(m, name));
        setButton(b.build());
    }
}
