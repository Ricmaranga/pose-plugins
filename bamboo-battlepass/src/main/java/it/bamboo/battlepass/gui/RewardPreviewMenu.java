package it.bamboo.battlepass.gui;

import it.bamboo.battlepass.BambooBattlepass;
import it.bamboo.battlepass.model.Lane;
import it.bamboo.battlepass.model.Pass;
import it.bamboo.battlepass.model.Reward;
import it.bamboo.core.BambooCore;
import it.bamboo.core.gui.BambooGui;
import it.bamboo.core.gui.GuiButton;
import it.bamboo.core.text.Text;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** Everything one reward gives: each item as it will arrive, plus currencies. Right-click on a reward opens it. */
public final class RewardPreviewMenu extends BambooGui<BambooBattlepass> {

    private final String passId;
    private final int level;
    private final Lane lane;
    private final int returnPage;

    public RewardPreviewMenu(BambooBattlepass plugin, Player viewer, String passId, int level, Lane lane, int returnPage) {
        super(plugin, viewer, plugin.gui().string("preview-menu.title", "&8Level {level} reward")
                .replace("{level}", String.valueOf(level)), 4);
        this.passId = passId;
        this.level = level;
        this.lane = lane;
        this.returnPage = returnPage;
    }

    @Override
    protected void build() {
        Pass pass = plugin.passes().get(passId);
        if (pass == null) {
            abort(plugin.messages().get("pass.not-found", "input", passId));
            return;
        }
        Reward reward = pass.reward(level, lane);
        List<ItemStack> items = reward == null ? List.of() : reward.items();
        for (int i = 0; i < items.size() && i < 27; i++) {
            ItemStack item = items.get(i);
            setButton(GuiButton.builder().customItem(item).amount(TrackMenu.displayAmount(item)).hideExtras(false).slot(i).build());
        }

        List<String> lore = new ArrayList<>();
        lore.add(lane == Lane.PREMIUM ? plugin.gui().string("preview-menu.premium", "&6Premium reward")
                : plugin.gui().string("preview-menu.free", "&fFree reward"));
        if (reward != null) {
            List<String> currencies = reward.currencies().describe(BambooCore.get().currencies());
            if (!currencies.isEmpty()) {
                lore.add("");
                String format = plugin.gui().string("content-line", "&8 • &f{content}");
                for (String c : currencies) lore.add(Text.apply(format, "content", c));
            }
            if (!reward.commands().isEmpty()) {
                String extra = plugin.gui().string("preview-menu.extras", "&7...and more extras!");
                if (!extra.isEmpty()) {
                    lore.add("");
                    lore.add(extra);
                }
            }
        }
        setButton(GuiButton.builder().material(Material.PAPER)
                .name(reward == null ? "&7No reward" : plugin.rewards().displayName(reward))
                .lore(lore).slot(31).build());
        setButton(GuiButton.backButton(27, e -> navigate(() -> TrackMenu.forPlayer(plugin, viewer, passId, returnPage))));
        for (int i = 27; i < 36; i++) {
            if (!buttons.containsKey(i)) setButton(GuiButton.filler(i, Material.BLACK_STAINED_GLASS_PANE));
        }
    }
}
