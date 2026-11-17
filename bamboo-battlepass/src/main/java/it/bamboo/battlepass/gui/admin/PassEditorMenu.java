package it.bamboo.battlepass.gui.admin;

import it.bamboo.battlepass.BambooBattlepass;
import it.bamboo.battlepass.gui.TrackMenu;
import it.bamboo.battlepass.model.Pass;
import it.bamboo.battlepass.model.XpCurve;
import it.bamboo.battlepass.util.Dates;
import it.bamboo.core.BambooCore;
import it.bamboo.core.economy.gui.PriceEditorGui;
import it.bamboo.core.gui.BambooGui;
import it.bamboo.core.gui.GuiButton;
import it.bamboo.core.util.Numbers;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiPredicate;

/** Settings of one pass. The pass is looked up on every build and after every prompt, so a reload never edits a stale copy. */
public final class PassEditorMenu extends BambooGui<BambooBattlepass> {

    private final String passId;

    public PassEditorMenu(BambooBattlepass plugin, Player viewer, String passId) {
        super(plugin, viewer, "&4&lPass: &r" + nameOf(plugin, passId), 5);
        this.passId = passId;
    }

    private static String nameOf(BambooBattlepass plugin, String id) {
        Pass p = plugin.passes().get(id);
        return p == null ? id : p.name();
    }

    private void reopen() {
        new PassEditorMenu(plugin, viewer, passId).open();
    }

    @Override
    protected void build() {
        Pass pass = plugin.passes().get(passId);
        if (pass == null) {
            abort(plugin.messages().get("pass.not-found", "input", passId));
            return;
        }
        ZoneId zone = plugin.settings().zone();
        Pass.Status status = pass.status(Instant.now());

        setButton(GuiButton.builder().material(Material.NETHER_STAR).name(pass.name()).slot(4)
                .lore("&7Id: &f" + pass.id(), "&7Status: " + PassListMenu.statusText(status),
                        "&7Players open it with &f/battlepass").build());

        setButton(GuiButton.builder().material(Material.NAME_TAG).name("&eName").slot(10)
                .lore("&7Current: &r" + pass.name(), "", "&a▶ Click to change").onClick(e -> ask("admin.enter-name", (p, in) -> {
                    p.setName(in);
                    return true;
                })).build());

        setButton(GuiButton.toggle(11, "&eEnabled", pass.enabled(), e -> {
            Pass p = plugin.passes().get(passId);
            if (p == null) return;
            p.setEnabled(!p.enabled());
            plugin.passes().changed(p);
            refresh();
        }));

        setButton(GuiButton.builder().material(Material.EXPERIENCE_BOTTLE).name("&eLevels").slot(12)
                .lore("&7Current: &f" + pass.levels(), "&7Max: &f" + Pass.MAX_LEVELS, "",
                        "&7Rewards above the new last level", "&7are kept, but hidden.", "", "&a▶ Click to change")
                .onClick(e -> ask("admin.enter-levels", (p, in) -> {
                    Integer n = Numbers.parseInt(in);
                    if (n == null || n < 1 || n > Pass.MAX_LEVELS) return invalid(in);
                    p.setLevels(n);
                    return true;
                })).build());

        XpCurve c = pass.curve();
        setButton(GuiButton.builder().material(Material.LAPIS_LAZULI).name("&eXP for level 1").slot(13)
                .lore("&7Current: &f" + Numbers.format(c.perLevel()),
                        "&7Level " + pass.levels() + " needs &f" + Numbers.format(c.required(pass.levels())),
                        "&7Whole pass: &f" + Numbers.format(c.totalFor(pass.levels())) + " XP", "", "&a▶ Click to change")
                .onClick(e -> ask("admin.enter-xp", (p, in) -> {
                    Long n = Numbers.parseLong(in);
                    if (n == null || n < 1) return invalid(in);
                    p.setCurve(new XpCurve(n, p.curve().increasePerLevel()));
                    return true;
                })).build());

        setButton(GuiButton.builder().material(Material.AMETHYST_SHARD).name("&eExtra XP per level").slot(14)
                .lore("&7Current: &f" + Numbers.format(c.increasePerLevel()),
                        "&7Each level needs this much more", "&7XP than the one before. 0 = flat.", "", "&a▶ Click to change")
                .onClick(e -> ask("admin.enter-xp-increase", (p, in) -> {
                    Long n = Numbers.parseLong(in);
                    if (n == null || n < 0) return invalid(in);
                    p.setCurve(new XpCurve(p.curve().perLevel(), n));
                    return true;
                })).build());

        setButton(dateButton(15, "&eStart", pass.start(), zone, true));
        setButton(dateButton(16, "&eEnd", pass.end(), zone, false));

        String perm = pass.premiumPermission();
        setButton(GuiButton.builder().material(Material.TRIPWIRE_HOOK).name("&6Premium permission").slot(20)
                .lore("&7Current: &f" + perm + (pass.customPremiumPermission() == null ? " &8(default)" : ""),
                        "&7Players with it get premium.", "", "&a▶ Click to change", "&7Type &fdefault &7to reset.")
                .onClick(e -> ask("admin.enter-permission", (p, in) -> {
                    p.setPremiumPermission(Prompts.isClear(in) ? null : in);
                    return true;
                })).build());

        List<String> priceLore = new ArrayList<>();
        if (pass.premiumPrice().isFree()) {
            priceLore.add("&7Not for sale in game:");
            priceLore.add("&7premium only via permission");
            priceLore.add("&7or &f/battlepass premium&7.");
        } else {
            priceLore.add("&7Price:");
            for (String line : pass.premiumPrice().describe(BambooCore.get().currencies())) priceLore.add("&8 • &f" + line);
        }
        priceLore.add("");
        priceLore.add("&a▶ Click to edit the price");
        setButton(GuiButton.builder().material(Material.GOLD_INGOT).name("&6Premium price").lore(priceLore).slot(22)
                .onClick(e -> navigate(() -> new PriceEditorGui(plugin, viewer, "&4Premium price: &r" + pass.name(), pass.premiumPrice(),
                        price -> {
                            Pass p = plugin.passes().get(passId);
                            if (p == null) return;
                            p.setPremiumPrice(price);
                            plugin.passes().changed(p);
                        }, this::reopen))).build());

        setButton(GuiButton.builder().material(Material.CHEST).name("&aRewards").slot(24)
                .lore("&7Opens the track as players see it.", "&7Click any reward slot to edit it.", "", "&a▶ Click to open")
                .onClick(e -> navigate(() -> TrackMenu.forEditor(plugin, viewer, passId, 0))).build());

        setButton(GuiButton.builder().material(Material.TNT).name("&c&lDelete pass")
                .lore("&7Removes the pass and its rewards.", "&7Player progress files keep their", "&7numbers but nothing uses them.", "",
                        "&c⚠ Shift-click to confirm").slot(31)
                .onLeft(e -> plugin.messages().send(viewer, "admin.delete-confirm"))
                .onShiftLeft(e -> {
                    plugin.passes().delete(passId);
                    plugin.messages().send(viewer, "admin.deleted", "id", passId);
                    navigate(() -> new PassListMenu(plugin, viewer, 0));
                }).build());

        setButton(GuiButton.backButton(36, e -> navigate(() -> new PassListMenu(plugin, viewer, 0))));
        setButton(GuiButton.closeButton(40));
        fillEmpty(GuiButton.filler(0, Material.BLACK_STAINED_GLASS_PANE));
    }

    private GuiButton dateButton(int slot, String name, Instant value, ZoneId zone, boolean start) {
        return GuiButton.builder().material(Material.CLOCK).name(name).slot(slot)
                .lore("&7Current: &f" + PassListMenu.orDash(Dates.format(value, zone)),
                        "&7Zone: &f" + zone.getId(),
                        "", "&a▶ Click to change", "&7Type &fnone &7to remove it.")
                .onClick(e -> ask("admin.enter-date", (p, in) -> {
                    Instant parsed = null;
                    if (!Prompts.isClear(in)) {
                        parsed = Dates.parse(in, plugin.settings().zone());
                        if (parsed == null) return invalid(in);
                    }
                    Instant s = start ? parsed : p.start();
                    Instant end = start ? p.end() : parsed;
                    if (s != null && end != null && !end.isAfter(s)) {
                        plugin.messages().send(viewer, "admin.end-before-start");
                        return false;
                    }
                    if (start) p.setStart(parsed);
                    else p.setEnd(parsed);
                    return true;
                })).build();
    }

    /** Closes the menu, asks in chat, applies the change to the current pass, saves and reopens. */
    private void ask(String messageKey, BiPredicate<Pass, String> apply) {
        close();
        Prompts.ask(plugin, viewer, messageKey, input -> {
            Pass p = plugin.passes().get(passId);
            if (p != null && apply.test(p, input)) {
                plugin.passes().changed(p);
                plugin.messages().send(viewer, "admin.saved");
            }
            reopen();
        }, this::reopen);
    }

    private boolean invalid(String input) {
        plugin.messages().send(viewer, "admin.invalid-value", "input", input);
        return false;
    }
}
