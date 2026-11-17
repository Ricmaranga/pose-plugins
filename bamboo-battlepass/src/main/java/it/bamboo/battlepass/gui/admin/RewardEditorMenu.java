package it.bamboo.battlepass.gui.admin;

import it.bamboo.battlepass.BambooBattlepass;
import it.bamboo.battlepass.gui.TrackMenu;
import it.bamboo.battlepass.model.Lane;
import it.bamboo.battlepass.model.Pass;
import it.bamboo.battlepass.model.Reward;
import it.bamboo.core.BambooCore;
import it.bamboo.core.economy.gui.PriceEditorGui;
import it.bamboo.core.gui.BambooGui;
import it.bamboo.core.gui.GuiButton;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Edits the reward of one level in one lane.
 * <ul>
 *     <li>Top three rows: the items given. Click an empty slot with an item on the cursor, or shift-click an item in
 *     your inventory, to add a <b>copy</b> (your own item is never taken). Click an item to remove it.</li>
 *     <li>Bottom: icon, name, console commands, currencies, clear.</li>
 * </ul>
 * Every change is saved at once. The pass is looked up on every change, so a reload never edits a stale copy.
 */
public final class RewardEditorMenu extends BambooGui<BambooBattlepass> {

    private static final int ITEM_SLOTS = Reward.MAX_ITEMS; // 0..26
    private static final int ICON_SLOT = 36;

    private final String passId;
    private final int level;
    private final Lane lane;
    private final int returnPage;

    public RewardEditorMenu(BambooBattlepass plugin, Player viewer, String passId, int level, Lane lane, int returnPage) {
        super(plugin, viewer, "&4&lLevel " + level + " · " + (lane == Lane.PREMIUM ? "&6&lPremium" : "&f&lFree"), 6);
        this.passId = passId;
        this.level = level;
        this.lane = lane;
        this.returnPage = returnPage;
    }

    private void reopen() {
        new RewardEditorMenu(plugin, viewer, passId, level, lane, returnPage).open();
    }

    @Override
    protected void build() {
        Pass pass = plugin.passes().get(passId);
        if (pass == null) {
            abort(plugin.messages().get("pass.not-found", "input", passId));
            return;
        }
        Reward reward = pass.reward(level, lane);
        Reward shown = reward == null ? new Reward() : reward;

        List<ItemStack> items = shown.items();
        for (int i = 0; i < items.size() && i < ITEM_SLOTS; i++) {
            ItemStack item = items.get(i);
            List<String> lore = new ArrayList<>();
            ItemMeta meta = item.getItemMeta();
            if (meta != null && meta.hasLore() && meta.getLore() != null) lore.addAll(meta.getLore());
            lore.add("");
            lore.add("&7Gives: &f" + item.getAmount());
            lore.add("&c▶ Click to remove");
            int index = i;
            setButton(GuiButton.builder().customItem(item).amount(TrackMenu.displayAmount(item)).hideExtras(false)
                    .lore(lore).slot(i)
                    .onClick(e -> edit(r -> r.removeItem(index))).build());
        }

        setButton(GuiButton.builder().material(Material.BOOK).name("&eHow to edit").slot(31)
                .lore("&7Add an item: put it on your cursor", "&7and click an empty slot above,",
                        "&7or shift-click it in your inventory.", "&7Only a copy is added.", "",
                        "&7Remove an item: click it.", "",
                        "&7Commands run from the console.", "&7Placeholders: &f{player} {uuid} {level} {pass}").build());

        // ---- icon
        ItemStack icon = shown.icon();
        GuiButton.Builder iconButton = GuiButton.builder().slot(ICON_SLOT).name("&eIcon")
                .lore(icon == null ? "&7Automatic: the first item" : "&7Custom icon",
                        "", "&7Click with an item on your cursor", "&7to use it as the icon.", "&7Right-click to go back to automatic.")
                .onRight(e -> edit(r -> r.setIcon(null)));
        if (icon != null) iconButton.customItem(icon).amount(1);
        else iconButton.material(Material.ITEM_FRAME);
        setButton(iconButton.build());

        // ---- name
        setButton(GuiButton.builder().material(Material.NAME_TAG).name("&eName").slot(38)
                .lore("&7Current: &r" + (shown.name() == null ? "&7automatic (" + plugin.rewards().displayName(shown) + "&7)" : shown.name()),
                        "", "&a▶ Click to change", "&7Right-click to go back to automatic.")
                .onLeft(e -> {
                    close();
                    Prompts.ask(plugin, viewer, "admin.enter-reward-name", input -> {
                        edit(r -> r.setName(Prompts.isClear(input) ? null : input));
                        reopen();
                    }, this::reopen);
                })
                .onRight(e -> edit(r -> r.setName(null))).build());

        // ---- commands
        List<String> cmdLore = new ArrayList<>();
        List<String> commands = shown.commands();
        if (commands.isEmpty()) cmdLore.add("&7None");
        for (int i = 0; i < commands.size() && i < 10; i++) cmdLore.add("&8/" + "&f" + commands.get(i));
        if (commands.size() > 10) cmdLore.add("&7...and " + (commands.size() - 10) + " more");
        cmdLore.add("");
        cmdLore.add("&a▶ Click to add one");
        cmdLore.add("&7Right-click: remove the last one");
        cmdLore.add("&7Shift-right-click: remove all");
        setButton(GuiButton.builder().material(Material.COMMAND_BLOCK).name("&eConsole commands").lore(cmdLore).slot(40)
                .onLeft(e -> {
                    close();
                    Prompts.ask(plugin, viewer, "admin.enter-command", input -> {
                        edit(r -> r.addCommand(input));
                        reopen();
                    }, this::reopen);
                })
                .onRight(e -> edit(Reward::removeLastCommand))
                .onShiftRight(e -> edit(Reward::clearCommands)).build());

        // ---- currencies (bbCore's price editor, reused as "amounts to give")
        List<String> curLore = new ArrayList<>();
        List<String> described = shown.currencies().describe(BambooCore.get().currencies());
        if (described.isEmpty()) curLore.add("&7None");
        for (String line : described) curLore.add("&8 • &f" + line);
        curLore.add("");
        curLore.add("&7Money, XP levels, points or any");
        curLore.add("&7bbCore currency, paid on claim.");
        curLore.add("");
        curLore.add("&a▶ Click to edit");
        setButton(GuiButton.builder().material(Material.GOLD_INGOT).name("&eCurrencies").lore(curLore).slot(42)
                .onClick(e -> navigate(() -> new PriceEditorGui(plugin, viewer, "&4Currencies: level " + level, shown.currencies(),
                        price -> edit(r -> r.setCurrencies(price)), this::reopen))).build());

        // ---- clear
        setButton(GuiButton.builder().material(Material.TNT).name("&c&lClear this reward")
                .lore("&7Removes items, commands, currencies,", "&7name and icon.", "", "&c⚠ Shift-click to confirm").slot(44)
                .onLeft(e -> plugin.messages().send(viewer, "admin.clear-confirm"))
                .onShiftLeft(e -> edit(Reward::clear)).build());

        setButton(GuiButton.backButton(45, e -> navigate(() -> TrackMenu.forEditor(plugin, viewer, passId, returnPage))));
        setButton(GuiButton.builder().material(Material.PAPER).name("&7Level &f" + level + " &8· " + (lane == Lane.PREMIUM ? "&6Premium" : "&fFree"))
                .lore(reward == null || reward.isEmpty() ? "&c⚠ Gives nothing yet" : "&aReady").slot(49).build());
        setButton(GuiButton.closeButton(53));

        // Only the lower half gets a filler: the item area must stay empty so admins can drop items into it.
        for (int i = ITEM_SLOTS; i < inventory.getSize(); i++) {
            if (!buttons.containsKey(i)) setButton(GuiButton.filler(i, Material.BLACK_STAINED_GLASS_PANE));
        }
    }

    /** Applies a change to the current reward (created if missing), saves and redraws. */
    private void edit(Consumer<Reward> change) {
        Pass pass = plugin.passes().get(passId);
        if (pass == null) {
            close();
            return;
        }
        change.accept(pass.rewardOrCreate(level, lane));
        plugin.passes().changed(pass);
        if (viewer.getOpenInventory().getTopInventory() == inventory) refresh();
    }

    private void addItem(ItemStack item) {
        Pass pass = plugin.passes().get(passId);
        if (pass == null) return;
        if (pass.rewardOrCreate(level, lane).items().size() >= Reward.MAX_ITEMS) {
            plugin.messages().send(viewer, "admin.reward-full", "max", Reward.MAX_ITEMS);
            return;
        }
        edit(r -> r.addItem(item));
    }

    /** An item on the cursor dropped on the item area or the icon; the cursor item itself stays where it is. */
    @Override
    protected boolean onTopClick(InventoryClickEvent event) {
        ItemStack cursor = event.getCursor();
        if (cursor == null || cursor.getType().isAir()) return false;
        int raw = event.getRawSlot();
        if (raw >= 0 && raw < ITEM_SLOTS) addItem(cursor.clone());
        else if (raw == ICON_SLOT) edit(r -> r.setIcon(cursor.clone()));
        // With an item on the cursor no other button reacts, so a misclick can't clear the reward.
        return true;
    }

    /** Lets admins pick up items from their inventory to drop them on the item area. */
    @Override
    protected boolean allowPlayerInventoryClicks() {
        return true;
    }

    /** Shift-click in the admin's inventory adds a copy (the move itself is blocked by bbCore). */
    @Override
    protected void onPlayerInventoryClick(InventoryClickEvent event) {
        if (!event.getClick().isShiftClick()) return;
        ItemStack clicked = event.getCurrentItem();
        if (clicked == null || clicked.getType().isAir()) return;
        event.setCancelled(true);
        addItem(clicked.clone());
    }
}
