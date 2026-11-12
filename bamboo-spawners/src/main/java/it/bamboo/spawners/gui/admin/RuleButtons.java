package it.bamboo.spawners.gui.admin;

import it.bamboo.core.BambooCore;
import it.bamboo.core.economy.gui.PriceEditorGui;
import it.bamboo.core.gui.GuiButton;
import it.bamboo.core.gui.BambooGui;
import it.bamboo.spawners.BambooSpawners;
import it.bamboo.spawners.model.AccessRule;
import it.bamboo.spawners.model.Availability;
import it.bamboo.spawners.model.UnlockScope;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * The five buttons that edit an {@link AccessRule}, shared by the level, feature and shop-entry editors:
 * enabled, availability (EVERYONE / PERMISSION / LOCKED), permission node, unlock scope (PLAYER / CREDIT), costs.
 */
final class RuleButtons {

    private RuleButtons() {
    }

    /**
     * @param slots   five slots, in the order above
     * @param current reads the latest rule (it may have changed since the menu was built)
     * @param save    stores the new rule (the caller persists it)
     */
    static List<GuiButton> create(BambooSpawners plugin, BambooGui<BambooSpawners> gui, Player viewer, int[] slots,
                                  Supplier<AccessRule> current, Consumer<AccessRule> save, String unlockId, String title) {
        AccessRule rule = current.get();
        List<GuiButton> out = new ArrayList<>(5);

        out.add(GuiButton.builder()
                .material(rule.enabled() ? Material.LIME_DYE : Material.GRAY_DYE)
                .name(rule.enabled() ? "&aEnabled" : "&cDisabled")
                .lore("&7Disabled = nobody can get this,", "&7whatever the availability.", "", "&eClick to toggle")
                .slot(slots[0])
                .onLeft(e -> {
                    save.accept(current.get().withEnabled(!current.get().enabled()));
                    gui.refresh();
                }).build());

        Material availIcon = switch (rule.availability()) {
            case EVERYONE -> Material.OAK_DOOR;
            case PERMISSION -> Material.NAME_TAG;
            case LOCKED -> Material.IRON_BARS;
        };
        out.add(GuiButton.builder()
                .material(availIcon)
                .name("&eAvailability: &f" + rule.availability())
                .lore(mark(rule.availability() == Availability.EVERYONE) + "EVERYONE &8- anyone who can pay",
                        mark(rule.availability() == Availability.PERMISSION) + "PERMISSION &8- needs the permission below",
                        mark(rule.availability() == Availability.LOCKED) + "LOCKED &8- must be unlocked first",
                        "",
                        "&7Unlock from console / Tebex:",
                        "&f/spawners unlock <player> " + unlockId + " [amount]",
                        "&7or permission &fbbspawners.unlock." + unlockId,
                        "",
                        "&eClick to cycle")
                .slot(slots[1])
                .onLeft(e -> {
                    save.accept(current.get().withAvailability(current.get().availability().next()));
                    gui.refresh();
                }).build());

        out.add(GuiButton.builder()
                .material(Material.PAPER)
                .name("&ePermission")
                .lore("&7Current: &f" + (rule.permission().isEmpty() ? "(none)" : rule.permission()),
                        "&7Used when availability is PERMISSION.",
                        "", "&eLeft-click &7to type a new one", "&cShift-right-click &7to clear")
                .slot(slots[2])
                .onLeft(e -> {
                    gui.close();
                    BambooCore.get().chatInput().prompt(plugin, viewer, plugin.messages().get("admin.enter-permission"), text -> {
                        save.accept(current.get().withPermission(text.replace(" ", "")));
                        gui.open();
                    }, gui::open);
                })
                .onShiftRight(e -> {
                    save.accept(current.get().withPermission(""));
                    gui.refresh();
                }).build());

        out.add(GuiButton.builder()
                .material(rule.scope() == UnlockScope.PLAYER ? Material.PLAYER_HEAD : Material.SUNFLOWER)
                .name("&eUnlock scope: &f" + rule.scope())
                .lore(mark(rule.scope() == UnlockScope.PLAYER) + "PLAYER &8- one unlock works on all",
                        "&8   of the player's spawners, forever",
                        mark(rule.scope() == UnlockScope.CREDIT) + "CREDIT &8- each unlock is used up",
                        "&8   by one spawner (or one item bought)",
                        "", "&7Only matters when availability is LOCKED.", "", "&eClick to toggle")
                .slot(slots[3])
                .onLeft(e -> {
                    save.accept(current.get().withScope(current.get().scope().next()));
                    gui.refresh();
                }).build());

        List<String> costLore = new ArrayList<>();
        costLore.add("&7In-game cost (any currency).");
        costLore.add("&7Still charged after an unlock.");
        costLore.add("");
        costLore.addAll(List.of(plugin.feedback().costLines(rule.price()).split("\n")));
        costLore.add("");
        costLore.add("&eClick to edit");
        out.add(GuiButton.builder()
                .material(Material.GOLD_INGOT)
                .name("&6Costs")
                .lore(costLore)
                .slot(slots[4])
                .onLeft(e -> gui.navigate(() -> new PriceEditorGui(plugin, viewer, "&8Costs: " + title, current.get().price(),
                        price -> save.accept(current.get().withPrice(price)), gui::open)))
                .build());
        return out;
    }

    private static String mark(boolean selected) {
        return selected ? "&a▶ &f" : "&8  ";
    }
}
