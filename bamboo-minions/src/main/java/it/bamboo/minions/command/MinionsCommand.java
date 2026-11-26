package it.bamboo.minions.command;

import it.bamboo.core.command.BambooCommand;
import it.bamboo.core.command.CommandContext;
import it.bamboo.core.command.ReloadCommand;
import it.bamboo.core.command.SubCommand;
import it.bamboo.core.util.Players;
import it.bamboo.minions.BambooMinions;
import it.bamboo.minions.gui.MyMinionsMenu;
import it.bamboo.minions.gui.ShopMenu;
import it.bamboo.minions.model.MinionType;
import it.bamboo.minions.service.MinionItems;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** {@code /minions [shop | give | list | reload]}. */
public final class MinionsCommand {

    private final BambooMinions plugin;

    public MinionsCommand(BambooMinions plugin) {
        this.plugin = plugin;
    }

    public void register() {
        BambooCommand cmd = new BambooCommand(plugin, "minions", plugin.messages())
                .onNoArgsPlayer(BambooMinions.USE, p -> new MyMinionsMenu(plugin, p, p.getUniqueId(), p.getName()).open());

        cmd.add(new SubCommand("shop", List.of("buy"), BambooMinions.SHOP, "", "Buy minions", true, 0) {
            @Override
            public void execute(CommandContext ctx) {
                if (!plugin.shopHasTypes()) {
                    ctx.reply("shop.empty");
                    return;
                }
                new ShopMenu(plugin, ctx.player()).open();
            }
        });

        cmd.add(new SubCommand("give", List.of(), BambooMinions.ADMIN, "<player> <type> [tier] [amount]",
                "Give minion items", false, 2) {
            @Override
            public void execute(CommandContext ctx) {
                Player target = Players.online(ctx.arg(0));
                if (target == null) {
                    ctx.reply("give.offline", "player", ctx.arg(0));
                    return;
                }
                MinionType type = plugin.catalog().type(ctx.arg(1));
                if (type == null) {
                    ctx.reply("give.unknown-type", "type", ctx.arg(1), "types", String.join(", ", typeIds()));
                    return;
                }
                Integer tier = ctx.intArg(2, 1), amount = ctx.intArg(3, 1);
                if (tier == null || amount == null) return;
                tier = Math.max(1, Math.min(tier, plugin.catalog().maxTier()));
                amount = Math.max(1, Math.min(amount, 64));
                ItemStack item = plugin.items().create(type, MinionItems.Info.fresh(type.id(), tier), target);
                Players.giveOrDrop(target, item, amount);
                ctx.reply("give.done", "amount", amount, "name", type.name(), "player", target.getName());
                if (!target.equals(ctx.sender())) plugin.messages().send(target, "give.received", "amount", amount, "name", type.name());
            }

            @Override
            public List<String> tabComplete(CommandContext ctx) {
                if (ctx.size() == 1) return BambooCommand.filter(Players.onlineNames(), ctx.arg(0));
                if (ctx.size() == 2) return BambooCommand.filter(typeIds(), ctx.arg(1));
                if (ctx.size() == 3) {
                    List<String> tiers = new ArrayList<>();
                    for (int i = 1; i <= plugin.catalog().maxTier(); i++) tiers.add(Integer.toString(i));
                    return BambooCommand.filter(tiers, ctx.arg(2));
                }
                return List.of();
            }
        });

        cmd.add(new SubCommand("list", List.of("of"), BambooMinions.ADMIN, "<player>", "See a player's minions", true, 1) {
            @Override
            public void execute(CommandContext ctx) {
                Player viewer = ctx.player();
                ctx.knownPlayer(ctx.arg(0), target -> {
                    if (viewer.isOnline()) {
                        new MyMinionsMenu(plugin, viewer, target.getUniqueId(), CommandContext.nameOf(target, ctx.arg(0))).open();
                    }
                });
            }

            @Override
            public List<String> tabComplete(CommandContext ctx) {
                return ctx.size() == 1 ? BambooCommand.filter(Players.onlineNames(), ctx.arg(0)) : List.of();
            }
        });

        cmd.add(new ReloadCommand(plugin, BambooMinions.ADMIN, "Reload config.yml, minions.yml, gui.yml and messages.yml"));
        cmd.register();
    }

    private List<String> typeIds() {
        List<String> ids = new ArrayList<>();
        for (MinionType t : plugin.catalog().types()) ids.add(t.id());
        return ids;
    }
}
