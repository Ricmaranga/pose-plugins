package it.bamboo.battlepass.gui;

import it.bamboo.battlepass.BambooBattlepass;
import it.bamboo.battlepass.model.Pass;
import it.bamboo.battlepass.model.PassProgress;
import it.bamboo.battlepass.model.XpCurve;
import it.bamboo.core.gui.GuiButton;
import it.bamboo.core.gui.ItemTemplate;
import it.bamboo.core.gui.PaginatedGui;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.time.Instant;
import java.util.List;

/** Shown by {@code /battlepass} when more than one pass is open at the same time. */
public final class PassPickerMenu extends PaginatedGui<BambooBattlepass, Pass> {

    public PassPickerMenu(BambooBattlepass plugin, Player viewer, int page) {
        super(plugin, viewer, plugin.gui().string("pass-picker.title", "&8Battle passes"), 3, page);
    }

    @Override
    protected List<Pass> entries() {
        return plugin.passes().visible(Instant.now());
    }

    @Override
    protected GuiButton entryButton(Pass pass, int slot) {
        Instant now = Instant.now();
        PassProgress p = plugin.players().get(viewer.getUniqueId()).progress(pass.id());
        XpCurve.Progress prog = plugin.progress().progress(pass, p);
        int claimable = plugin.rewards().claimable(viewer, pass).size();
        ItemTemplate t = plugin.gui().template("pass-picker.entry", ItemTemplate.of(0, Material.NETHER_STAR, "{pass}",
                "&7Level: &f{level}&7/&f{max_level}", "&7Status: {status}", "&7Ends in: &f{time_left}",
                "&7Rewards to claim: &f{claimable}", "", "&e▶ Click to open"));
        String id = pass.id();
        return t.withSlot(slot).toBuilder(
                        "pass", pass.name(),
                        "level", prog.level(),
                        "max_level", pass.levels(),
                        "status", MenuText.status(plugin, pass, now),
                        "time_left", MenuText.timeLeft(plugin, pass, now),
                        "claimable", claimable)
                .glow(claimable > 0)
                .onClick(e -> navigate(() -> TrackMenu.forPlayer(plugin, viewer, id)))
                .build();
    }

    @Override
    protected GuiButton emptyButton(int slot) {
        return GuiButton.builder().material(Material.BARRIER).name(plugin.messages().get("pass.none-open")).slot(slot).build();
    }
}
