# Implementation plan: PoseCore + PoseSpawners + Trophies 2.1

Status: **v2, approved 2026-11-11** (in progress)

---

## v2 changes (your feedback): the key word is CUSTOMIZABLE

| # | Change | How it works |
|---|---|---|
| C1 | **No hard-coded prices or currency.** | Every price (level upgrades, features, shop entries) is a *list of costs*, and each cost names any registered currency: `vault`, `exp_levels`, `exp_points`, item currencies defined in PoseCore's config (e.g. `item:diamond`), `playerpoints` (auto-hooked if installed), or any currency another plugin registers through the PoseCore API. An empty list means free. Shipped numbers are only examples. |
| C2 | **Locked upgrades** (bought with real money, e.g. on Tebex). | Every level, feature and shop entry has an `availability`: `EVERYONE`, `PERMISSION` or `LOCKED`, plus an `enabled` switch. `LOCKED` is unlocked from console or in game with `/spawners unlock <player or uuid> <id> [amount]`, revoked with `/spawners lock`, and viewed with `/spawners unlocks`. The permission `posespawners.unlock.<id>` unlocks too, for rank perks. |
| C3 | **Unlock scope** per upgrade. | `PLAYER`: a permanent unlock for all of that player's spawners. `CREDIT`: each unlock is one use on one spawner (good for "buy 1 virtual storage"). After unlocking, the in-game costs (if any) still apply, so admins can combine both. |
| C4 | **Any number of levels.** | `levels` is a free list (1..N). Optional per-mob level tracks (e.g. a separate Blaze table). Removing levels never breaks existing spawners or items: their level is clamped to the new maximum. |
| C5 | **In-game admin editor** (`/spawners admin`). | GUI for: levels (add / remove / edit stats), availability, unlock scope, costs (currency picker + amount), features, shop entries, global toggles. Saves to the YAML files and re-applies changes to loaded spawners live. The generic **price editor GUI** lives in PoseCore so every future Pose plugin can reuse it. |
| C6 | **Deliverable = Java source** (Maven projects). | No jars handed over. I still compile when the Maven domains are reachable, only to prove the code builds. |
| C7 | Defaults. | Virtual storage and chest link ship as `LOCKED` with no in-game cost once unlocked. Level upgrades ship as `EVERYONE` with example Vault costs. |
| C8 | Phase order. | This round: PoseCore + PoseSpawners. Next round: Trophies 2.1 migration (section 5). |

---

## 0. Decisions locked in

| Topic | Decision | Why |
|---|---|---|
| Platforms | Spigot + Paper **1.20.6+**, Java 21 | Your pick. 1.20.5 renamed enchantments/particles and added item components, so starting at 1.20.6 lets the code use the modern API without reflection fallbacks. |
| Core plugin | **PoseCore** (`it.pose.core`), separate jar, every Pose plugin has `depend: [PoseCore]` | Your ecosystem requirement. One copy of the GUI/economy/text code on the server instead of one shaded copy per plugin. |
| Spawner plugin | **PoseSpawners** (`it.pose.spawners`) | Name avoids clashing with the many plugins called "Spawners" on SpigotMC. Easy to rename. |
| Extras | Stacking, holograms, per-player limits, virtual loot storage, chest output | Your picks. Virtual storage and chest link are **paid upgrades** per spawner. |
| Currencies | Vault money by default; every price in the configs can instead use `EXP_LEVELS` or `EXP_POINTS` | Vault covers economy servers; XP prices make the plugin usable on servers without an economy. |
| Storage | SQLite (`spawners.db`), in-memory registry, async batched writes | Spigot and Paper ship the SQLite driver, so nothing extra is bundled. See section 4.2 for why it isn't block PDC. |
| Trophies source | Rebuilt from the decompiled 2.0.1 jar, delivered as a full source tree **plus a `.patch`** against the 2.0.1 baseline | You chose "work from the jar"; the patch matches your preference for diff-based delivery. |
| Build check | Maven multi-module build once you allow the Maven domains | You chose to allow them. Checked at 14:45: they're still blocked, so I'll re-test before building. |

---

## 1. What I did to reach this plan

1. **Extracted the jar** and read `plugin.yml`, `config.yml` and the embedded `pom.xml` to get the exact build setup (Spigot API 1.18.2, bStats 3.2.1, ViaVersion 4.9.2, Java 21).
2. **Decompiled all 46 classes** with Vineflower 1.11.1 (downloaded from GitHub because Maven Central is blocked here): about 3,700 lines of source.
3. **Mapped the architecture**: entry point → managers → GUIs → listeners. Then I separated what is generic (GUI framework, chat input, colour codes, update checker, bStats, version detection) from what is Trophies-only.
4. **Reviewed every listener and GUI for exploits**, tracing each click type (`SHIFT`, `NUMBER_KEY`, `SWAP_OFFHAND`, `DOUBLE_CLICK`, drag) through `GuiListener` and `InventoryItemClickListener`. Section 2 has the results.
5. **Checked Bukkit semantics** behind suspicious lines, e.g. `ConfigurationSection.contains(path)` also counts *default* values, which breaks `MigrationManager`.
6. **Asked you 4 scoping questions** (version, extras, source, build) and designed around the answers.
7. **Designed each spawner feature against its exploit surface** (section 4.6), because economy plugins usually fail through dupes, not through crashes.

---

## 2. Trophies 2.0.1 review: bugs found

File/line references are to the decompiled source. All of these get fixed in Trophies 2.1 (section 5).

| # | Severity | Where | Problem | Fix |
|---|---|---|---|---|
| T1 | **High** | `GuiListener.onClick` + `BaseGui.handleClick` | Clicks in the **player** inventory are never cancelled. The paginated admin GUIs (trophy list, player list, material picker) only fill row 36-44, so the content area and the bottom row have empty slots: a shift-click moves the admin's item into the GUI. The next navigation builds a new GUI and the item is **deleted**. | Core `GuiListener` cancels every click/drag while the top inventory is a `PoseGui`, unless the GUI explicitly opts in for player-inventory clicks. |
| T2 | **High** | `InventoryItemClickListener.preventTrophyStorage` (l.46-67) | The "no trophies in containers" rule can be bypassed: **(a)** pressing **F** (`ClickType.SWAP_OFFHAND`) over a chest slot swaps the off-hand trophy into the chest, because only `NUMBER_KEY` is checked; **(b)** `InventoryDragEvent` isn't handled, so dragging a trophy across chest slots stores it; **(c)** a dropped trophy can be picked up by a hopper. | Check the off-hand item on `SWAP_OFFHAND`, cancel drags that touch top-inventory slots, cancel `InventoryPickupItemEvent` for trophy items. |
| T3 | Medium | `MigrationManager.runMigration` (l.22) | `getConfig().contains("messages.trophy-unlocked")` returns `true` even for a legacy config, because `contains(path)` counts the defaults loaded from the jar's `config.yml`. The legacy-config backup **never runs**. | `contains(path, true)` (ignore defaults). |
| T4 | Medium | `ParticleManager.spawnPlacementEffect` (l.98-111) | For every particle × every player in the world, `getClientProtocol` runs `Class.forName` + `getAPI()` by reflection. With 15 particles and 100 players that is about 1,500 reflective calls every 2 ticks for 4 seconds. | Cache the Via API handle once; compute the eligible-viewer list once per run (not per particle). |
| T5 | Low | `ShowcaseGui` (l.16) | Every showcase opened creates a brand-new `TrophyManager`, used only for `getLockedMaterial`. It's wasted work and a trap if `TrophyManager` ever loads files in its constructor. | Use `plugin.getTrophyManager()`. |
| T6 | Low | `AdminTrophyEditorGui.build` (l.29-31) | If the trophy is missing, `build()` closes the inventory, but `open()` still opens an empty editor right after. | Core `PoseGui.build()` can call `abort()`, and then `open()` stops. |
| T7 | Low | All GUIs | `openInventory`/`closeInventory` are called **inside** `InventoryClickEvent`, which the Bukkit docs warn against (desync and ghost-item issues on some versions). | Core navigation (`gui.navigate(...)`, `gui.close()`) runs on the next tick. |
| T8 | Low | `ParticleManager.detectServerProtocol` | Every 1.21.x server maps to protocol 767; 1.21.2+ are 768-771+. | Moved to core `ServerVersion` with a correct table. |
| T9 | Low | `UpdateChecker` | No connect/read timeouts (a dead SpigotMC API pins a thread forever). `setDoOutput(true)` on a GET. A plain string comparison reports your newer dev builds as "new version available". | Core `UpdateChecker`: timeouts, semantic version compare. |
| T10 | Low | `pom.xml` | `maven-shade-plugin` is declared **twice** (3.5.1 and 3.6.0), which Maven warns about and can make shade run twice. bStats is relocated into the **root** package `it.pose.trophies`, so `it.pose.trophies.config/json/charts` are bStats classes mixed with yours. | Single shade declaration; bStats comes from PoseCore (relocated to `it.pose.core.libs.bstats`). |
| T11 | Low | `plugin.yml` | `version: 2.0.1` is hard-coded although resource filtering is on. | `version: ${project.version}`. |
| T12 | Low | `TrophiesCommand.handleUnlock/handleGive` | `args[2].toLowerCase()`: an ID typed by hand with capitals in `trophies.yml` can never be given or unlocked. | Case-insensitive lookup in `TrophyManager`. |
| T13 | Low | `TrophiesCommand.handlePurge`, `AdminPurgeConfirmGui` | `Bukkit.getOfflinePlayer(String)` can block the main thread with a Mojang lookup. Purged offline data stays cached forever. | Name lookup against known players only; unload offline entries after a purge. |
| T14 | Perf | `PlayerDataManager.save` | Synchronous YAML write on the main thread on every placement or unlock. | Snapshot on main thread → write on core's async writer. |
| T15 | Compat | `GuiButton`, `TrophyItemFactory` | `Enchantment.DURABILITY` no longer exists in the 1.20.5+ API (it's `UNBREAKING`). It only works at runtime thanks to Spigot's bytecode rewriting, and won't compile against 1.20.6. | Core `ItemBuilder.glow()` uses `setEnchantmentGlintOverride(true)`: no fake enchant needed. |
| T16 | UX | `ChatInputListener` | No timeout and no cancel word: an admin who walks away keeps a pending prompt until they log out, and their next chat message silently becomes a trophy name. | Core `ChatInput`: configurable timeout + `cancel` keyword + feedback message. |

---

## 3. Architecture

![Architecture](docs/architecture.png)

### 3.1 How plugins interact with each other

- **Hard dependency on the core**: `depend: [PoseCore]`. Bukkit then loads PoseCore first and lets the plugin see its classes.
- **API version guard**: PoseCore exposes `PoseCore.API_VERSION` (an int). Each `PosePlugin` declares `requiredCoreApi()`. If the installed core is older, the plugin disables itself with one clear console line ("PoseSpawners needs PoseCore API 2+, found 1. Update PoseCore.") instead of crashing with `NoSuchMethodError`.
- **Plugin to plugin**: two channels, both standard Bukkit, so non-Pose plugins can use them too:
  1. **Events**: PoseSpawners fires `SpawnerPlaceEvent`, `SpawnerBreakEvent`, `SpawnerUpgradeEvent`, `SpawnerStackEvent`, `SpawnerPurchaseEvent`, `VirtualLootGenerateEvent`. Example later on: Trophies listens (soft-depend) and unlocks a "Max-level spawner" trophy.
  2. **Services**: `SpawnersAPI` is registered in Bukkit's `ServicesManager` (query a spawner, give a spawner item, read a player's count/limit).
- **Shared GUI listener**: one listener in PoseCore handles the GUIs of **all** Pose plugins. When any Pose plugin disables (e.g. `/reload`, PlugMan), the core closes that plugin's open GUIs first. Without this, a GUI left open during a reload has no listener anymore, and players can take its items.

### 3.2 Repository layout (Maven multi-module)

```text
pose-plugins/
  pom.xml               parent: versions, plugin management, Java 21
  pose-core/            -> PoseCore-1.0.0.jar
  pose-spawners/        -> PoseSpawners-1.0.0.jar
  trophies/             -> Trophies-2.1.0.jar
```

`mvn package` from the root builds all three in the right order. `mvn install` publishes PoseCore to your local Maven repo so a future standalone project can depend on it.

---

## 4. Files to create

### 4.1 PoseCore (`pose-core`): all [NEW]

| Package / file | Responsibility | Reused from Trophies? |
|---|---|---|
| `PoseCore.java` | Main class. Wires services, static accessor `PoseCore.get()`, `API_VERSION`. | - |
| `plugin/PosePlugin.java` | Abstract base every Pose plugin extends: core-version guard, config + messages bootstrap, bStats, update check, `onPoseEnable/onPoseDisable` hooks, ordered shutdown. | replaces `TrophiesPlugin` boilerplate |
| `plugin/ModuleRegistry.java` | Knows which Pose plugins are loaded; used for `/posecore` info and GUI cleanup. | - |
| `gui/PoseGui.java` | Successor of `BaseGui`: `InventoryHolder`, `build()`, `abort()`, `refresh()`, next-tick `navigate()`/`close()`, `onClose` hook, opt-in player-inventory clicks. | `BaseGui` (improved) |
| `gui/GuiButton.java` | Same builder API you know, plus per-click-type actions (`onLeft`, `onRight`, `onShift`) and a cooldown against click spam. | `GuiButton` (compatible API) |
| `gui/PaginatedGui.java` | Generic page logic (content slots, prev/next buttons, page indicator). Removes the copy-pasted paging code in 3 admin GUIs. | extracted pattern |
| `gui/ConfirmGui.java` | Reusable yes/no dialog (purge, delete, expensive purchases). | `AdminPurgeConfirmGui` pattern |
| `gui/GuiListener.java` | Full click/drag protection (fixes T1), routes clicks, closes a plugin's GUIs on `PluginDisableEvent`. | `GuiListener` (rewritten) |
| `gui/ItemTemplate.java` | Builds a button from a config section (`material`, `name`, `lore`, `slot`, `glow`, `head`), so every GUI in every plugin is configurable the same way. | - |
| `input/ChatInput.java` | Chat prompts with timeout, `cancel` word, main-thread callback (fixes T16). | `ChatInputListener` (improved) |
| `item/ItemBuilder.java` | Fluent item creation outside GUIs: name, lore, glint override, flags, PDC, custom-model-data. | split out of `GuiButton.Builder` |
| `item/Skulls.java` | Base64 texture heads via `PlayerProfile`, cached per texture. | `GuiButton.createCustomSkull` |
| `text/Text.java` | `&` codes **and** `&#RRGGBB` hex, without depending on BungeeCord chat. | `GuiButton.colorize` |
| `text/Messages.java` | `messages.yml` loader: prefix, `{placeholders}`, optional PlaceholderAPI, missing-key fallback. | the `getConfig().getString("messages...")` pattern |
| `config/ConfigUpdater.java` | Adds new keys from the jar's default file to the server's file and **keeps admin edits and comments**. Version stamp for migrations. | `MigrationManager` idea, generalised |
| `economy/Currency.java`, `CurrencyType.java`, `Price.java` | `has / withdraw / deposit / format`. `Price` = amount + currency, parsed from config (`5000` or `{amount: 30, currency: EXP_LEVELS}`). | - |
| `economy/VaultCurrency.java`, `ExpLevelCurrency.java`, `ExpPointsCurrency.java` | Implementations. Vault is resolved lazily so load order doesn't matter. | - |
| `economy/Transactions.java` | **Fail-first** helper: validate → withdraw → mutate → refund on exception. | your Stock Market pattern |
| `hologram/HologramService.java`, `Hologram.java` | Non-persistent `TextDisplay` holograms (never saved to disk, so a crash leaves no orphans), respawned on chunk load, removed on disable, tagged in PDC for a defensive cleanup sweep. | - |
| `storage/SqlDatabase.java` | SQLite connection (WAL mode) + **single-thread writer** executor; flushes and waits on shutdown. | - |
| `storage/AsyncYaml.java` | Snapshot-then-write YAML saves (used for T14). | - |
| `scheduler/Tasks.java` | `sync`, `async`, `later`, `timer` helpers bound to the owning plugin. | - |
| `command/PoseCommand.java`, `SubCommand.java`, `CommandContext.java` | Sub-command tree with permission, usage, player-only flag and automatic tab completion. | `TrophiesCommand` pattern |
| `compat/ServerVersion.java`, `ClientVersion.java` | Correct protocol table (fixes T8); ViaVersion handle cached once (fixes T4). | `ParticleManager` parts |
| `util/BlockPos.java` | Immutable record (world UUID, x, y, z) + chunk key, used as map key everywhere. | - |
| `util/Cooldowns.java`, `Numbers.java`, `Durations.java` | Cooldown map, `1.2k / 3.4M` formatting, `1h 2m` formatting. | - |
| `update/UpdateChecker.java` | Timeouts + semantic compare (fixes T9). | `UpdateChecker` (fixed) |
| `libs/bstats/**` | bStats, shaded and relocated **once** for all Pose plugins. | - |
| `resources/plugin.yml`, `config.yml` | `/posecore` (version, loaded modules, reload). | - |

### 4.2 PoseSpawners: key design choices (with reasons)

| Question | Choice | Reasoning |
|---|---|---|
| Where is spawner data stored? | **In-memory registry + SQLite**, *not* the block's PDC | Limits ("how many spawners does this player own?") and holograms/virtual ticking ("which spawners are in this chunk?") are global questions. Block PDC can only answer them by scanning chunks. One source of truth also avoids two copies drifting apart. |
| What if WorldEdit deletes a spawner? | Entries are **validated on chunk load**: if the block is no longer a spawner, the entry and its storage are removed | No dangling entries, no ghost holograms, no permanent limit slot used up. |
| Natural dungeon spawners? | Not in the registry until someone interacts with them; then they're adopted as level 1, no owner | Natural spawners can't fill the database, but they can still be upgraded or mined (configurable). |
| How do upgrades change spawning? | Write `min/maxSpawnDelay`, `spawnCount`, `maxNearbyEntities`, `requiredPlayerRange`, `spawnRange` onto the `CreatureSpawner` and let **vanilla** do the spawning | Zero extra CPU for normal spawners, and compatible with mob-stacker plugins. Writes happen in a safe order: Bukkit throws if min > max, so when the new min is above the current max, the max is written first. |
| How does virtual mode stop real mobs? | Vanilla spawning is disabled for that block (player range set to 0), and **PoseSpawners' own ticker** generates loot | Cancelling `SpawnerSpawnEvent` isn't a safe trigger: in vanilla the delay is only reset after a *successful* spawn, so when every spawn is cancelled the spawner can retry on every tick. That costs CPU, and loot tied to that event could generate every tick, which is an exploit. Range 0 switches the vanilla logic off completely (a *negative* range would mean "unlimited", so the code never writes one). The ticker is deterministic and only visits spawners in loaded chunks. |
| Loot source? | `loot.yml` per mob (material, min/max, chance) + XP per mob, with defaults for ~25 common spawner mobs | Version-independent (vanilla loot tables need a real entity to roll), fully admin-tunable, and storage only ever contains **plain materials**, so there's no item-meta dupe surface. |
| How does storage count space? | `Material → long amount`; used slots = Σ ceil(amount / maxStack); capacity comes from the spawner's level | Compact in the DB, and the GUI is just a **view** of this model, so closing or reopening the GUI or having two viewers can't dupe. |
| Stacking and upgrade cost | Stack = N identical spawners on one block. Upgrade cost = level cost **× N** (configurable) | Otherwise players stack 64 spawners and pay for one upgrade. |
| Chest link | Paid upgrade (needs virtual storage). You click "Link", then **open** the chest you want within the radius (default 8 blocks) in 30 seconds | Opening the chest goes through protection plugins (WorldGuard, Lands, GriefPrevention) naturally, so you can never link a chest you aren't allowed to open, and the plugin needs no hooks. The link is re-checked on every delivery; overflow goes to virtual storage. |
| Protection plugins in general | Listeners run at `HIGH` with `ignoreCancelled = true`; interaction respects `useInteractedBlock() == DENY` | If a claim plugin blocks the action, PoseSpawners never sees it. |

![Spawner flow](docs/spawner-flow.png)

### 4.3 PoseSpawners: all [NEW]

| Package / file | Responsibility |
|---|---|
| `PoseSpawners.java` | Main class (extends `PosePlugin`), wiring, `SpawnersAPI` registration. |
| `api/SpawnersAPI.java` + `api/event/*.java` (6 events) | Public API for the ecosystem (section 3.1). |
| `model/SpawnerData.java` | Position, entity type, level, stack, owner, `virtualUnlocked`, `chestLinkUnlocked`, linked chest, XP, dirty flag. |
| `model/SpawnerLevel.java` | Record: delays, spawn count, max nearby, player range, spawn range, storage slots, upgrade `Price`. |
| `model/VirtualStorage.java` | Material → amount model, capacity math, add/take/clear, sell value. |
| `config/SpawnersConfig.java` | Typed and **validated** view of `config.yml` (bad values → warning + default, never a crash). |
| `config/LevelTable.java`, `ShopCatalog.java`, `LootTables.java`, `SellPrices.java` | Parsers for `levels.yml`, `shop.yml`, `loot.yml`, `prices.yml`. |
| `manager/SpawnerRegistry.java` | `Map<BlockPos, SpawnerData>` + chunk index + owner index (O(1) limit checks). |
| `manager/SpawnerItemFactory.java` | Spawner items with type + level in PDC, configurable name/lore, validation of forged items. |
| `manager/SpawnerApplier.java` | Writes level × stack stats to the block (safe ordering). |
| `manager/UpgradeService.java` | Level upgrades, virtual-storage purchase, chest-link purchase (fail-first, events). |
| `manager/StackService.java`, `LimitService.java` | Stack rules (same type + same level, max stack, permission overrides); limits from `posespawners.limit.<n>`. |
| `manager/VirtualLootTicker.java` | Timer over active virtual spawners in loaded chunks, player-in-range check, loot rolls, time budget per tick. |
| `manager/ChestLinkService.java` | Link mode, validation, inserting into the container, overflow. |
| `manager/HologramController.java` | Hologram text per spawner (`{type} {level} {stack} {storage}`), throttled updates (max 1/s). |
| `storage/SpawnerRepository.java` | SQLite schema + migrations, load-all on enable, batched dirty flush every 30 s and on disable. |
| `listener/PlaceListener.java`, `BreakListener.java`, `InteractListener.java` | Place (limits, validation), break (tool rules, owner rule, stack -1, drop item + storage + XP), right-click (open GUI, stack, **block spawn-egg type changes**). |
| `listener/ExplosionListener.java`, `ChunkListener.java`, `ChestLinkListener.java`, `SpawnListener.java` | Explosion rules; chunk load/unload (validate, activate, holograms); link-mode chest opening; safety net that cancels vanilla spawns for virtual spawners. |
| `gui/SpawnerGui.java` | Main menu: stats now → next level, upgrade button with cost, stack info, buy/open virtual storage, buy/link chest. |
| `gui/StorageGui.java` | Paginated storage: click to take a stack, shift-click to take all of a material, **Sell all**, **Collect XP**. |
| `gui/ShopGui.java`, `ShopCategoryGui.java`, `ShopPurchaseGui.java` | Categories → spawners → quantity selector (configurable steps, e.g. 1/8/16/64), confirm for large purchases. |
| `command/SpawnersCommand.java` | Sub-commands below. |
| `resources/plugin.yml`, `config.yml`, `levels.yml`, `shop.yml`, `loot.yml`, `prices.yml`, `gui.yml`, `messages.yml` | All tunables; every GUI button is an `ItemTemplate`. |

### 4.4 Example level table (`upgrades.yml`, editable in game; the number of levels, every stat, every cost and every currency are up to the admin)

Level 1 equals vanilla (delay 200-800 ticks, 4 mobs, 6 nearby, range 16).

| Level | Delay (ticks) | Mobs/spawn | Max nearby | Player range | Storage slots | Upgrade cost |
|---|---|---|---|---|---|---|
| 1 | 200-800 | 4 | 6 | 16 | 9 | (vanilla) |
| 2 | 180-640 | 5 | 8 | 20 | 18 | $5,000 |
| 3 | 150-500 | 6 | 10 | 24 | 27 | $15,000 |
| 4 | 120-400 | 7 | 12 | 28 | 36 | $40,000 |
| 5 | 100-300 | 8 | 16 | 32 | 54 | $100,000 |

One-time upgrades (defaults): Virtual storage **$25,000**, Chest link **$10,000** (needs virtual storage). All prices × stack size by default.

### 4.5 Commands and permissions

| Command | Permission | Default |
|---|---|---|
| `/spawners` or `/spawners shop` | `posespawners.shop` | everyone |
| `/spawners info` (looked-at spawner) | `posespawners.info` | everyone |
| `/spawners limit [player]` | `posespawners.limit.check` (`.others` for others) | everyone / op |
| `/spawners list [player]` | `posespawners.list` (`.others`) | everyone / op |
| `/spawners give <player> <type> [level] [amount]` | `posespawners.admin` | op |
| `/spawners setlevel <n>` / `setstack <n>` | `posespawners.admin` | op |
| `/spawners reload` | `posespawners.admin` | op |
| (action) place / mine / stack / upgrade | `posespawners.place` / `.mine` / `.stack` / `.upgrade` | everyone |
| (action) mine natural spawners | `posespawners.mine.natural` | configurable |
| (action) change type with spawn egg | `posespawners.eggchange` | op |
| (action) open/break other players' spawners | `posespawners.bypass.owner` | op |
| limits | `posespawners.limit.<n>`, `posespawners.limit.unlimited` | config default |

Aliases: `/spawner`, `/pspawners`. I'm not using `/sp`, because other plugins often register it.

### 4.6 Exploit checklist (each one gets a guard in code)

| # | Exploit | Guard |
|---|---|---|
| E1 | Taking items out of GUIs (shift, number key, F, double-click collect, drag) | Core `GuiListener` cancels all of them by default. |
| E2 | Duping storage by closing, reopening or two viewers | Storage model is the source of truth; GUI re-renders from it after every action. |
| E3 | Breaking a spawner while someone has its storage open | Viewers' GUIs are closed **before** contents drop. |
| E4 | Stack 64, pay one upgrade | Cost × stack size. |
| E5 | Buy a cheap pig spawner, change it to blaze with a spawn egg | Egg type-change blocked without `posespawners.eggchange`; if allowed, the registry is updated. |
| E6 | Place/break loop for vanilla spawner XP | `setExpToDrop(0)` whenever the spawner item is dropped. |
| E7 | Charged but item not received (full inventory) | Space checked **before** withdrawal; refund if `addItem` fails anyway. |
| E8 | Forged spawner items (NBT editors, creative) | Entity type must be allowed in config, level must exist, else the item is rejected on place. |
| E9 | Linking someone else's chest | Linking only by actually opening it (protection plugins decide); radius + container re-validated per delivery. |
| E10 | Selling crafted/enchanted items via storage | Storage only holds plain materials generated by loot tables; sell prices only from `prices.yml`. |
| E11 | Exceeding limits via stacking | Limits checked on place **and** on stack (stack-weighted, configurable). |
| E12 | `/reload` with GUIs open | Core closes GUIs on plugin disable; repository flush is synchronous on disable. |
| E13 | XP integer overflow | XP stored as `long`, paid out in safe chunks. |
| E14 | Explosions destroying stored loot | `explosions.mode: PROTECT / DROP / DESTROY` (default PROTECT). |

---

## 5. Trophies 2.1.0 migration (from the decompiled 2.0.1 source)

| Action | File(s) | Change |
|---|---|---|
| [DELETE] | `gui/BaseGui`, `gui/GuiButton`, `listener/GuiListener`, `listener/ChatInputListener`, `UpdateChecker` | Replaced by PoseCore. |
| [DELETE] | `MetricsBase`, `bukkit/Metrics`, `charts/*`, `config/MetricsConfig`, `json/*` | Mis-relocated bStats copy (T10); the core provides it. |
| [MODIFY] | `TrophiesPlugin` | Extends `PosePlugin`; bStats/update check via core. |
| [MODIFY] | `gui/ShowcaseGui`, `gui/admin/*` (9 files) | Imports → `it.pose.core.gui`; navigation via `navigate()`; paging via `PaginatedGui`; purge via `ConfirmGui`; T5, T6, T7. |
| [MODIFY] | `listener/InventoryItemClickListener` | T2: off-hand swap, drag, hopper pickup. |
| [MODIFY] | `manager/ParticleManager` | T4, T8 via core `ClientVersion`. |
| [MODIFY] | `manager/MigrationManager` | T3. |
| [MODIFY] | `manager/PlayerDataManager` | T14 async saves; T13 unload after purge. |
| [MODIFY] | `manager/TrophyManager`, `command/TrophiesCommand` | T12 case-insensitive IDs; T13 safe offline lookup. |
| [MODIFY] | `manager/TrophyItemFactory` | T15 glint override. |
| [MODIFY] | `pom.xml`, `plugin.yml` | Module of the parent POM, Spigot API 1.20.6, `api-version: '1.20'`, `depend: [PoseCore]`, filtered version (T10, T11). |

You get: the full `trophies/` source tree **and** `trophies-2.0.1-to-2.1.0.patch` (diff against the decompiled baseline), so you can apply only the hunks you want onto your own copy.

---

## 6. Build and verification

| Step | What | Proves |
|---|---|---|
| V1 | `mvn -B clean package` on the parent POM | All 3 jars compile against Spigot API 1.20.6 + Vault API. |
| V2 | JUnit 5 tests for pure logic: hex colour parsing, version compare, `Price` parsing, level-table validation, storage capacity math, loot-roll bounds, `BlockPos` keys, config-updater merge | Core maths and parsing are right. |
| V3 | MockBukkit tests (if it resolves for 1.20.6): GUI click-type matrix (E1), shop purchase with full inventory (E7), upgrade cost × stack (E4) | The exploit guards actually fire. |
| V4 | *(optional)* Boot a real Paper 1.20.6 server in my workspace with the 3 jars + Vault, and read the console | Plugins enable cleanly, configs generate, commands register. Needs 3 more domains: `fill.papermc.io`, `fill-data.papermc.io` (Paper download) and `piston-data.mojang.com` (Paper patches the vanilla jar on first start). |
| V5 | Manual review pass against sections 2 and 4.6 before handing over | Nothing on the lists was missed. |

Domains needed for V1-V3 (Settings > Capabilities): `repo1.maven.org`, `hub.spigotmc.org`, `repo.papermc.io`, `jitpack.io`.

---

## 7. Delivery order

| Phase | Content | Output |
|---|---|---|
| 1 | Parent POM + **PoseCore** | `PoseCore-1.0.0.jar` |
| 2 | PoseSpawners base: items, place/break, registry + DB, levels, upgrade GUI, shop | first testable jar |
| 3 | Stacking, limits, holograms | |
| 4 | Virtual storage, sell, XP, chest link | `PoseSpawners-1.0.0.jar` |
| 5 | Trophies 2.1.0 migration + fixes T1-T16 | `Trophies-2.1.0.jar` + `.patch` |
| 6 | Verification V1-V5, `system_architecture.md` | build log + test report |

Rough size: PoseCore ~2,500 lines, PoseSpawners ~5,500 lines, Trophies changes ~600 lines.

---

## 8. Your call before I start

1. **Names**: `PoseCore` / `PoseSpawners`, `/spawners` command: OK, or different?
2. **Defaults** in 4.4 (prices, 5 levels, × stack) and **owner-only** breaking/opening of player-placed spawners: OK as starting values?
3. **V4 real-server boot test**: worth allowing the 3 extra domains?

Reply "approved" (plus any changes) and I'll start Phase 1.
