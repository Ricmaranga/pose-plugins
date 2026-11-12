package it.bamboo.trophies.gui.admin;

import it.bamboo.core.gui.GuiButton;
import it.bamboo.core.gui.PaginatedGui;
import it.bamboo.trophies.BambooTrophies;
import it.bamboo.trophies.gui.ShowcaseMenu;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/** Online players: click to view their showcase, shift-click to purge their trophies. */
public final class PlayerListMenu extends PaginatedGui<BambooTrophies, Player> {

    public PlayerListMenu(BambooTrophies plugin, Player viewer, int page) {
        super(plugin, viewer, "&4&lView Player Showcase", 6, page);
    }

    @Override
    protected List<Player> entries() {
        List<Player> online = new ArrayList<>(Bukkit.getOnlinePlayers());
        online.sort(Comparator.comparing(Player::getName, String.CASE_INSENSITIVE_ORDER));
        return online;
    }

    @Override
    protected GuiButton entryButton(Player target, int slot) {
        UUID id = target.getUniqueId();
        String name = target.getName();
        return GuiButton.builder().material(Material.PLAYER_HEAD).skullOwner(target).name("&d" + name)
                .lore("&e▶ Click to view their showcase", "&c▶ Shift-click to purge player's trophies").slot(slot)
                .onLeft(e -> navigate(() -> new ShowcaseMenu(plugin, viewer, id)))
                .onShiftLeft(e -> Prompts.confirmPurge(plugin, viewer, id, name))
                .build();
    }

    @Override
    protected void decorate() {
        int size = inventory.getSize();
        setButton(GuiButton.backButton(size - 9, e -> navigate(() -> new AdminMenu(plugin, viewer))));
        setButton(GuiButton.builder().material(Material.OAK_SIGN).name("&eSearch Player")
                .lore("&7Type an online player's name", "&7to view their showcase").slot(size - 1)
                .onClick(e -> {
                    close();
                    int page = this.page;
                    Prompts.ask(plugin, viewer, "admin.enter-player", input -> {
                        Player target = Bukkit.getPlayerExact(input);
                        if (target == null) {
                            plugin.messages().send(viewer, "player-not-found", "input", input);
                            new PlayerListMenu(plugin, viewer, page).open();
                            return;
                        }
                        new ShowcaseMenu(plugin, viewer, target.getUniqueId()).open();
                    }, () -> new PlayerListMenu(plugin, viewer, page).open());
                }).build());
    }
}
