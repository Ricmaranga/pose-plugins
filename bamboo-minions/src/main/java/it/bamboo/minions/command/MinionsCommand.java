package it.bamboo.minions.command;

import it.bamboo.core.command.BambooCommand;
import it.bamboo.core.command.CommandContext;
import it.bamboo.core.command.ReloadCommand;
import it.bamboo.core.command.SubCommand;
import it.bamboo.core.util.Numbers;
import it.bamboo.core.util.Players;
import it.bamboo.minions.BambooMinions;
import it.bamboo.minions.gui.MyMinionsMenu;
import it.bamboo.minions.gui.ShopMenu;
import it.bamboo.minions.model.Minion;
import it.bamboo.minions.model.MinionType;
import it.bamboo.minions.service.MinionItems;
import org.bukkit.Location;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.RayTraceResult;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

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

        cmd.add(new SubCommand("remove", List.of("delete"), BambooMinions.ADMIN, "[near [radius] | player <name>] [confirm]",
                "Delete minions for good: no item back, storage lost", false, 0) {
            @Override
            public void execute(CommandContext ctx) {
                remove(ctx);
            }

            @Override
            public List<String> tabComplete(CommandContext ctx) {
                if (ctx.size() == 1) return BambooCommand.filter(List.of("near", "player"), ctx.arg(0));
                if (ctx.size() == 2 && "player".equalsIgnoreCase(ctx.arg(0))) return BambooCommand.filter(Players.onlineNames(), ctx.arg(1));
                if (ctx.size() == 2 && "near".equalsIgnoreCase(ctx.arg(0))) return BambooCommand.filter(List.of("16", "32", "64", "confirm"), ctx.arg(1));
                if (ctx.size() == 3) return BambooCommand.filter(List.of("confirm"), ctx.arg(2));
                return List.of();
            }
        });

        cmd.add(new ReloadCommand(plugin, BambooMinions.ADMIN, "Reload config.yml, minions.yml, gui.yml and messages.yml"));
        cmd.register();
    }

    /**
     * {@code /minions remove}: the minion looked at at once; with {@code near [radius]} or {@code player <name>},
     * first how many it would be, then the deletion when the same command ends with {@code confirm}.
     */
    private void remove(CommandContext ctx) {
        String mode = ctx.arg(0);
        boolean confirm = ctx.size() > 0 && "confirm".equalsIgnoreCase(ctx.arg(ctx.size() - 1));
        Player admin = ctx.player();
        if ((mode == null || mode.equalsIgnoreCase("near")) && admin == null) {
            // The console has no minion to look at and no place to measure from.
            ctx.reply("command.usage", "usage", "/" + ctx.label() + " remove player <name> [confirm]");
            return;
        }
        if (mode == null) {
            Minion m = lookedAt(admin);
            if (m == null) {
                ctx.reply("remove.look");
                return;
            }
            MinionType type = plugin.catalog().type(m.type());
            String name = type == null ? m.type() : type.name(), where = m.pos().describe();
            plugin.service().remove(m);
            ctx.reply("remove.done", "name", name, "owner", m.ownerName(), "where", where);
            plugin.service().tellRemoved(m.owner(), ctx.sender(), 1);
            return;
        }
        if (mode.equalsIgnoreCase("near")) {
            Integer typed = ctx.arg(1) == null ? null : Numbers.parseInt(ctx.arg(1));
            int radius = Math.max(1, Math.min(128, typed == null ? 16 : typed));
            List<Minion> found = new ArrayList<>();
            Location at = admin.getLocation();
            for (Minion m : plugin.registry().all()) {
                if (m.pos().distanceSquared(at) <= (double) radius * radius) found.add(m);
            }
            removeMany(ctx, found, "/" + ctx.label() + " remove near " + radius + " confirm", confirm);
            return;
        }
        if (mode.equalsIgnoreCase("player") && ctx.arg(1) != null && !ctx.arg(1).equalsIgnoreCase("confirm")) {
            String name = ctx.arg(1);
            ctx.knownPlayer(name, target -> removeMany(ctx, plugin.registry().owned(target.getUniqueId()),
                    "/" + ctx.label() + " remove player " + name + " confirm", confirm));
            return;
        }
        ctx.reply("command.usage", "usage", "/" + ctx.label() + " remove [near [radius] | player <name>] [confirm]");
    }

    private void removeMany(CommandContext ctx, List<Minion> found, String confirmCommand, boolean confirm) {
        if (found.isEmpty()) {
            ctx.reply("remove.none");
            return;
        }
        if (!confirm) {
            ctx.reply("remove.confirm", "count", found.size(), "command", confirmCommand);
            return;
        }
        Map<UUID, Integer> owners = new HashMap<>();
        for (Minion m : found) {
            owners.merge(m.owner(), 1, Integer::sum);
            plugin.service().remove(m); // a minion has nothing in the world to clear: unloaded ones go at once too
        }
        ctx.reply("remove.done-many", "count", found.size());
        owners.forEach((owner, count) -> plugin.service().tellRemoved(owner, ctx.sender(), count));
    }

    /** The minion the player looks at (within 6 blocks), or null. */
    private Minion lookedAt(Player p) {
        RayTraceResult hit = p.getWorld().rayTraceEntities(p.getEyeLocation(), p.getEyeLocation().getDirection(), 6, 0.3,
                e -> e instanceof ArmorStand && e.getPersistentDataContainer().has(plugin.minionKey(), PersistentDataType.STRING));
        if (hit == null || hit.getHitEntity() == null) return null;
        String id = hit.getHitEntity().getPersistentDataContainer().get(plugin.minionKey(), PersistentDataType.STRING);
        try {
            return id == null ? null : plugin.registry().get(UUID.fromString(id));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private List<String> typeIds() {
        List<String> ids = new ArrayList<>();
        for (MinionType t : plugin.catalog().types()) ids.add(t.id());
        return ids;
    }
}
