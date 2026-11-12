# Bamboo plugins (bbCore + bbSpawners)

Java 21 · Spigot/Paper 1.20.6+ · Maven multi-module

| Module | Jar | What it is |
|---|---|---|
| `bamboo-core` | `BambooCore-1.0.0.jar` | Shared library plugin: GUI framework, currencies (Vault / XP / items / PlayerPoints / custom), price editor GUI, chat input, holograms, messages, config updater, SQLite, commands. |
| `bamboo-spawners` | `BambooSpawners-1.0.0.jar` | Upgradable, stackable spawners: GUI shop, virtual loot storage, chest output, per-player limits, holograms, locked (store) upgrades, in-game admin editor. |

## Build

```bash
mvn clean package          # from this folder; builds both, runs the unit tests
```

Jars land in `bamboo-core/target/` and `bamboo-spawners/target/`. Server install: put **both** jars in `plugins/`
(bbSpawners declares `depend: [bbCore]`). Vault + an economy plugin are optional (needed only for `vault` prices).

To build bbSpawners against bbCore from a separate project later: `mvn install` here once, then depend on
`it.bamboo:bamboo-core:1.0.0` with `<scope>provided</scope>`.

## Admin quick start

| Want to... | Do this |
|---|---|
| Change levels, stats, prices, currencies | `/spawners admin` → Levels & upgrades (or edit `upgrades.yml`) |
| Add or remove levels | Admin → Levels → a track → *Add a level* / *Remove the top level* |
| Give one mob its own levels/prices | Admin → Levels → *Add a per-mob track* |
| Make an upgrade store-only | Set its availability to `LOCKED` |
| Sell it on Tebex / CraftingStore | Store command: `spawners unlock {username} virtual-storage 1` |
| Take it back (chargeback) | `spawners lock <player> virtual-storage` |
| Make it a rank perk | Availability `PERMISSION` + a node, or grant `bbspawners.unlock.<id>` |
| Use another currency | Any cost: `currency: exp_levels`, `item:diamond`, `playerpoints`, ... (`/bbcore currencies`) |

**Unlock ids:** `level-<n>`, `virtual-storage`, `chest-link`, `shop-<entry id>`.
**Unlock scope:** `PLAYER` = permanent for all of the player's spawners; `CREDIT` = each unlock is used up by one spawner (or one shop purchase).

## Commands

| Command | Permission |
|---|---|
| `/spawners` / `/spawners shop` | `bbspawners.shop` |
| `/spawners info` | `bbspawners.info` |
| `/spawners limit [player]` | `bbspawners.limit.check` (`.others`) |
| `/spawners list [player] [page]` | `bbspawners.list` (`.others`) |
| `/spawners give <player> <mob> [level] [amount]` | `bbspawners.admin` |
| `/spawners setlevel <n>` · `setstack <n>` (looked-at spawner) | `bbspawners.admin` |
| `/spawners unlock <player\|uuid> <id> [amount]` (console OK) | `bbspawners.admin` |
| `/spawners lock <player\|uuid> <id>` · `unlocks <player\|uuid>` | `bbspawners.admin` |
| `/spawners admin` · `/spawners reload` | `bbspawners.admin` |
| `/bbcore version\|modules\|currencies\|reload` | `bbcore.admin` |

Other permissions: `bbspawners.limit.<n>`, `bbspawners.limit.unlimited`, `bbspawners.stack.<n>`,
`bbspawners.eggchange`, `bbspawners.bypass.owner`, `bbspawners.sell.multiplier.<name>`, `bbspawners.unlock.<id>`.

> Operators have every *undefined* permission in Bukkit, so ops bypass `LOCKED` rules and get the best sell multiplier.

## Files

| File | Contents | Auto-updated with new keys? |
|---|---|---|
| `BambooCore/config.yml` | Currencies, chat input, holograms, GUI click cooldown | yes |
| `BambooSpawners/config.yml` | Mining, stacking, limits, holograms, virtual storage, chest link | yes |
| `upgrades.yml` | Level tracks + feature rules | no (admins delete levels on purpose) |
| `shop.yml` | Categories and entries | no |
| `loot.yml` · `prices.yml` | Virtual loot per mob · sell prices and multipliers | no |
| `gui.yml` · `messages.yml` | Every menu button and every message | yes |

## For other plugins (API)

```java
SpawnersAPI api = Bukkit.getServicesManager().load(SpawnersAPI.class);
api.getSpawner(block).ifPresent(info -> ...);

@EventHandler
public void onUpgrade(SpawnerUpgradeEvent e) { /* cancellable; fired before payment */ }
```

Events: `SpawnerPlaceEvent`, `SpawnerBreakEvent`, `SpawnerStackEvent`, `SpawnerUpgradeEvent`, `SpawnerPurchaseEvent`, `VirtualLootGenerateEvent`.
Custom currencies: `BambooCore.get().currencies().register(yourPlugin, yourCurrency)`; every Bamboo price can then use it.

New Bamboo plugin: extend `it.bamboo.core.plugin.BambooPlugin`, add `depend: [bbCore]`, use `BambooGui` / `GuiButton` exactly like in Trophies.
