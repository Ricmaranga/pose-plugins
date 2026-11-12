package it.bamboo.spawners.command;

import it.bamboo.core.command.CommandContext;
import it.bamboo.core.command.BambooCommand;
import it.bamboo.core.command.SubCommand;
import it.bamboo.core.util.Numbers;
import it.bamboo.core.util.Players;
import it.bamboo.spawners.BambooSpawners;
import it.bamboo.spawners.gui.ShopMenu;
import it.bamboo.spawners.gui.admin.AdminMenu;
import it.bamboo.spawners.model.SpawnerData;
import it.bamboo.spawners.model.UnlockIds;
import it.bamboo.spawners.model.UnlockScope;
import it.bamboo.spawners.service.UnlockRules;
import it.bamboo.spawners.service.UnlockService;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.block.Block;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * {@code /spawners}. Every admin sub-command works from the console, so stores (Tebex, CraftingStore, ...) can run
 * {@code spawners unlock {username} virtual-storage 1} after a real-money purchase, even if the player is offline.
 */
public final class SpawnersCommand {

    private final BambooSpawners plugin;

    public SpawnersCommand(BambooSpawners plugin) {
        this.plugin = plugin;
    }

    public void register() {
        BambooCommand cmd = new BambooCommand(plugin, "spawners", plugin.messages());
        cmd.onNoArgs(ctx -> {
            if (ctx.player() != null && ctx.sender().hasPermission("bbspawners.shop")) new ShopMenu(plugin, ctx.player()).open();
            else cmd.sendHelp(ctx.sender(), ctx.label());
        });

        cmd.add(new SubCommand("shop", List.of("buy"), "bbspawners.shop", "", "Open the spawner shop", true, 0) {
            @Override
            public void execute(CommandContext ctx) {
                new ShopMenu(plugin, ctx.player()).open();
            }
        });

        cmd.add(new SubCommand("info", List.of(), "bbspawners.info", "", "Info about the spawner you look at", true, 0) {
            @Override
            public void execute(CommandContext ctx) {
                SpawnerData d = target(ctx);
                if (d == null) return;
                int max = plugin.upgrades().track(d.type()).maxLevel();
                OfflinePlayer owner = d.owner() == null ? null : Bukkit.getOfflinePlayer(d.owner());
                ctx.reply("info.spawner", "type", plugin.names().entity(d.type()), "level", Math.min(d.level(), max),
                        "max_level", max, "stack", d.stack(),
                        "owner", owner == null || owner.getName() == null ? "-" : owner.getName(),
                        "virtual", d.hasVirtualStorage() ? "&ayes" : "&cno",
                        "chest", d.linkedChest() == null ? "-" : d.linkedChest().describe(),
                        "storage_used", d.storage().usedSlots(), "storage_max", d.storage().capacity(),
                        "xp", Numbers.format(d.storage().xp()));
            }
        });

        cmd.add(new SubCommand("limit", List.of(), "bbspawners.limit.check", "[player]", "Show spawner limit", false, 0) {
            @Override
            public void execute(CommandContext ctx) {
                Player target = ctx.player();
                if (ctx.size() > 0) {
                    if (!ctx.sender().hasPermission("bbspawners.limit.check.others")) {
                        ctx.reply("command.no-permission");
                        return;
                    }
                    target = Bukkit.getPlayerExact(ctx.arg(0));
                }
                if (target == null) {
                    ctx.reply("command.player-not-found", "input", ctx.arg(0, "?"));
                    return;
                }
                int limit = plugin.limits().limit(target);
                ctx.reply("limits.info", "player", target.getName(), "count", plugin.limits().count(target),
                        "limit", limit == Integer.MAX_VALUE ? "∞" : String.valueOf(limit));
            }

            @Override
            public List<String> tabComplete(CommandContext ctx) {
                return ctx.size() == 1 ? onlineNames() : List.of();
            }
        });

        cmd.add(new SubCommand("list", List.of(), "bbspawners.list", "[player] [page]", "List spawners", false, 0) {
            @Override
            public void execute(CommandContext ctx) {
                String name = ctx.arg(0);
                if (name != null && Numbers.parseInt(name) == null && !ctx.sender().hasPermission("bbspawners.list.others")) {
                    ctx.reply("command.no-permission");
                    return;
                }
                int page = 1;
                if (name != null && Numbers.parseInt(name) != null) {
                    page = Numbers.parseInt(name);
                    name = null;
                } else if (ctx.arg(1) != null && Numbers.parseInt(ctx.arg(1)) != null) {
                    page = Numbers.parseInt(ctx.arg(1));
                }
                if (name == null && ctx.player() == null) {
                    ctx.reply("command.usage", "usage", "/" + ctx.label() + " list <player> [page]");
                    return;
                }
                final int p = Math.max(1, page);
                String lookup = name == null ? ctx.player().getName() : name;
                Players.resolveAsync(plugin, lookup, op -> {
                    if (op == null) {
                        ctx.reply("command.player-not-found", "input", lookup);
                        return;
                    }
                    List<SpawnerData> list = plugin.registry().ownedBy(op.getUniqueId());
                    int pages = Math.max(1, (list.size() + 9) / 10);
                    int pg = Math.min(p, pages);
                    ctx.reply("list.header", "player", op.getName() == null ? lookup : op.getName(), "count", list.size(),
                            "page", pg, "pages", pages);
                    for (int i = (pg - 1) * 10; i < Math.min(list.size(), pg * 10); i++) {
                        SpawnerData d = list.get(i);
                        ctx.reply("list.line", "type", plugin.names().entity(d.type()), "level", d.level(), "stack", d.stack(),
                                "location", d.pos().describe(), "virtual", d.hasVirtualStorage() ? "✔" : "");
                    }
                });
            }
        });

        cmd.add(new SubCommand("give", List.of(), "bbspawners.admin", "<player> <mob> [level] [amount]", "Give spawner items", false, 2) {
            @Override
            public void execute(CommandContext ctx) {
                Player target = Bukkit.getPlayerExact(ctx.arg(0));
                if (target == null) {
                    ctx.reply("command.player-not-found", "input", ctx.arg(0));
                    return;
                }
                EntityType type = parseType(ctx.arg(1));
                if (type == null || !plugin.settings().isAllowed(type)) {
                    ctx.reply("give.invalid-type", "input", ctx.arg(1));
                    return;
                }
                Integer level = ctx.intArg(2, 1);
                Integer amount = ctx.intArg(3, 1);
                if (level == null || amount == null) return;
                int max = plugin.upgrades().track(type).maxLevel();
                int lvl = Math.max(1, Math.min(max, level));
                int amt = Math.max(1, Math.min(2304, amount));
                Players.giveOrDrop(target, plugin.items().create(type, lvl, 1), amt);
                ctx.reply("give.done", "player", target.getName(), "amount", amt, "type", plugin.names().entity(type), "level", lvl);
            }

            @Override
            public List<String> tabComplete(CommandContext ctx) {
                return switch (ctx.size()) {
                    case 1 -> onlineNames();
                    case 2 -> entityNames();
                    case 3 -> List.of("1", "2", "3", "5");
                    case 4 -> List.of("1", "16", "64");
                    default -> List.of();
                };
            }
        });

        cmd.add(new SubCommand("setlevel", List.of(), "bbspawners.admin", "<level>", "Set the level of the spawner you look at", true, 1) {
            @Override
            public void execute(CommandContext ctx) {
                SpawnerData d = target(ctx);
                Integer level = ctx.intArg(0, null);
                if (d == null || level == null) return;
                int max = plugin.upgrades().track(d.type()).maxLevel();
                d.setLevel(Math.max(1, Math.min(max, level)));
                plugin.lifecycle().changed(d);
                ctx.reply("admin.level-set", "level", d.level());
            }
        });

        cmd.add(new SubCommand("setstack", List.of(), "bbspawners.admin", "<size>", "Set the stack of the spawner you look at", true, 1) {
            @Override
            public void execute(CommandContext ctx) {
                SpawnerData d = target(ctx);
                Integer size = ctx.intArg(0, null);
                if (d == null || size == null) return;
                d.setStack(Math.max(1, size));
                plugin.lifecycle().changed(d);
                ctx.reply("admin.stack-set", "stack", d.stack());
            }
        });

        cmd.add(new SubCommand("unlock", List.of("grant"), "bbspawners.admin", "<player|uuid> <id> [amount]",
                "Unlock a locked upgrade (store command)", false, 2) {
            @Override
            public void execute(CommandContext ctx) {
                String id = UnlockIds.normalize(ctx.arg(1));
                if (UnlockRules.ruleOf(plugin, id) == null) {
                    ctx.reply("unlock.unknown-id", "id", id, "ids", String.join(", ", UnlockRules.allIds(plugin)));
                    return;
                }
                Integer amount = ctx.intArg(2, 1);
                if (amount == null) return;
                String who = ctx.arg(0);
                Players.resolveAsync(plugin, who, op -> {
                    if (op == null) {
                        ctx.reply("command.player-not-found", "input", who);
                        return;
                    }
                    UnlockScope scope = UnlockRules.scopeOf(plugin, id);
                    UnlockService.Entry e = plugin.unlocks().grant(op.getUniqueId(), id, scope, amount);
                    String name = op.getName() == null ? who : op.getName();
                    ctx.reply("unlock.granted", "player", name, "id", id, "scope", scope.name(),
                            "state", describe(e));
                    plugin.getLogger().info("Unlock granted: " + name + " (" + op.getUniqueId() + ") " + id + " -> " + describe(e)
                            + " by " + ctx.sender().getName());
                    Player online = op.getPlayer();
                    if (online != null) {
                        plugin.messages().send(online, "unlock.received", "id", id,
                                "feature", plugin.messages().raw("unlock-names." + id, id), "state", describe(e));
                    }
                });
            }

            @Override
            public List<String> tabComplete(CommandContext ctx) {
                return switch (ctx.size()) {
                    case 1 -> onlineNames();
                    case 2 -> UnlockRules.allIds(plugin);
                    case 3 -> List.of("1", "5", "10");
                    default -> List.of();
                };
            }
        });

        cmd.add(new SubCommand("lock", List.of("revoke"), "bbspawners.admin", "<player|uuid> <id>",
                "Remove an unlock (e.g. after a chargeback)", false, 2) {
            @Override
            public void execute(CommandContext ctx) {
                String id = UnlockIds.normalize(ctx.arg(1));
                String who = ctx.arg(0);
                Players.resolveAsync(plugin, who, op -> {
                    if (op == null) {
                        ctx.reply("command.player-not-found", "input", who);
                        return;
                    }
                    boolean removed = plugin.unlocks().revoke(op.getUniqueId(), id);
                    ctx.reply(removed ? "unlock.revoked" : "unlock.not-found", "player", op.getName() == null ? who : op.getName(), "id", id);
                    if (removed) plugin.getLogger().info("Unlock revoked: " + who + " " + id + " by " + ctx.sender().getName());
                });
            }

            @Override
            public List<String> tabComplete(CommandContext ctx) {
                return switch (ctx.size()) {
                    case 1 -> onlineNames();
                    case 2 -> UnlockRules.allIds(plugin);
                    default -> List.of();
                };
            }
        });

        cmd.add(new SubCommand("unlocks", List.of(), "bbspawners.admin", "<player|uuid>", "Show a player's unlocks", false, 1) {
            @Override
            public void execute(CommandContext ctx) {
                String who = ctx.arg(0);
                Players.resolveAsync(plugin, who, op -> {
                    if (op == null) {
                        ctx.reply("command.player-not-found", "input", who);
                        return;
                    }
                    Map<String, UnlockService.Entry> map = plugin.unlocks().of(op.getUniqueId());
                    ctx.reply("unlock.list-header", "player", op.getName() == null ? who : op.getName(), "count", map.size());
                    for (Map.Entry<String, UnlockService.Entry> e : map.entrySet()) {
                        ctx.reply("unlock.list-line", "id", e.getKey(), "state", describe(e.getValue()));
                    }
                });
            }

            @Override
            public List<String> tabComplete(CommandContext ctx) {
                return ctx.size() == 1 ? onlineNames() : List.of();
            }
        });

        cmd.add(new SubCommand("admin", List.of("editor"), "bbspawners.admin", "", "Open the in-game editor", true, 0) {
            @Override
            public void execute(CommandContext ctx) {
                new AdminMenu(plugin, ctx.player()).open();
            }
        });

        cmd.add(new SubCommand("reload", List.of("rl"), "bbspawners.admin", "", "Reload all files", false, 0) {
            @Override
            public void execute(CommandContext ctx) {
                plugin.reloadAll();
                ctx.reply("admin.reloaded");
            }
        });

        cmd.register();
    }

    private String describe(UnlockService.Entry e) {
        if (e.permanent()) return plugin.messages().raw("unlock.state-permanent", "permanent");
        return plugin.messages().raw("unlock.state-credits", "{credits} credit(s)").replace("{credits}", String.valueOf(e.credits()));
    }

    private SpawnerData target(CommandContext ctx) {
        Block b = ctx.player().getTargetBlockExact(6);
        if (b == null || b.getType() != Material.SPAWNER) {
            ctx.reply("info.look-at-spawner");
            return null;
        }
        SpawnerData d = plugin.registry().get(b);
        if (d == null) ctx.reply("info.not-managed");
        return d;
    }

    private static EntityType parseType(String text) {
        if (text == null) return null;
        try {
            return EntityType.valueOf(text.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static List<String> onlineNames() {
        List<String> names = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) names.add(p.getName());
        return names;
    }

    private List<String> entityNames() {
        List<String> names = new ArrayList<>();
        for (EntityType t : EntityType.values()) if (plugin.settings().isAllowed(t)) names.add(t.name().toLowerCase(Locale.ROOT));
        return names;
    }
}
