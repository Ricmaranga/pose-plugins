package it.bamboo.casino.gui;

import it.bamboo.casino.BambooCasino;
import it.bamboo.casino.config.GuiConfig;
import it.bamboo.casino.config.MachineStore;
import it.bamboo.casino.engine.slots.SlotMachine;
import it.bamboo.casino.gui.game.SlotsMenu;
import it.bamboo.core.gui.GuiButton;
import it.bamboo.core.gui.ItemTemplate;
import it.bamboo.core.gui.PaginatedGui;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

/** The slot machines a player can use, with their bet range and jackpot. */
public final class SlotPickerMenu extends PaginatedGui<BambooCasino, MachineStore.Machine> {

    public static final String MENU = "slots-picker";

    public SlotPickerMenu(BambooCasino plugin, Player viewer, int page) {
        super(plugin, viewer, plugin.gui().string(MENU + ".title", "&8Slot machines"), 4, page);
    }

    static List<MachineStore.Machine> usable(BambooCasino plugin, Player player) {
        List<MachineStore.Machine> out = new ArrayList<>();
        for (MachineStore.Machine m : plugin.machines().all()) {
            if (!m.settings().enabled()) continue;
            if (!m.permission().isEmpty() && !player.hasPermission(m.permission())) continue;
            out.add(m);
        }
        return out;
    }

    @Override
    protected List<MachineStore.Machine> entries() {
        return usable(plugin, viewer);
    }

    @Override
    protected GuiButton entryButton(MachineStore.Machine m, int slot) {
        GuiConfig g = plugin.gui();
        SlotMachine.Jackpot jp = m.engine().jackpot();
        String jackpot = jp == null ? "" : g.string(MENU + ".jackpot-line", "&6Jackpot: &e{jackpot}")
                .replace("{jackpot}", plugin.bank().format(m.settings().currency(), plugin.jackpots().pool(m.id(), jp.seed())));
        ItemTemplate t = g.template(MENU + ".machine", ItemTemplate.of(0, Material.GOLD_BLOCK, "{machine}", "{description}", "",
                "&7Reels: &f{reels} &8· &7Lines: &f{lines}", "&7Bet: &f{min} &7- &f{max}", "{jackpot}", "", "&aClick to play"));
        return t.toBuilder("machine", m.name(), "description", String.join("\n", m.description()),
                        "reels", m.engine().reels(), "lines", m.engine().lines().size(),
                        "min", plugin.bank().format(m.settings().currency(), m.settings().minBet()),
                        "max", plugin.bank().format(m.settings().currency(), m.settings().maxBet()), "jackpot", jackpot)
                .slot(slot).customItem(Icons.of(m.icon(), Material.GOLD_BLOCK)).glow(jp != null)
                .onClick(e -> navigate(() -> new SlotsMenu(plugin, viewer, m))).build();
    }

    @Override
    protected void decorate() {
        setButton(plugin.gui().template("bet-bar.back", ItemTemplate.of(0, Material.ARROW, "&c← Casino", "&7Back to the casino lobby"))
                .withSlot(inventory.getSize() - 9).toBuilder().onClick(e -> navigate(() -> new LobbyMenu(plugin, viewer))).build());
    }
}
