# System architecture notes (read before changing the Bamboo plugins)

## Ecosystem
- **bbCore** is a plugin, not a shaded lib. Every Bamboo plugin: `depend: [bbCore]`, main class extends `BambooPlugin`
  (implements `onBambooEnable/onBambooDisable`). `BambooCore.API_VERSION` + `BambooPlugin#requiredCoreApi()` guard version
  mismatches; compare with `BambooCore.apiVersion()` (a method: constants get inlined into dependents).
- bStats is shaded once, in bbCore, relocated to `it.bamboo.core.libs.bstats`. Plugins pass `bStatsId()`.
- Folders: every Bamboo plugin, bbCore included, keeps its files in `plugins/bbPlugins/<name>/`. Bukkit has no API for
  this, so `PluginFolders.relocate` (called from the `BambooPlugin` and `BambooCore` constructors, before anything reads
  a file) repoints JavaPlugin's private `dataFolder` and `configFile` by reflection; old plugin jars follow too. The old
  `plugins/<name>` is moved there once (both present: the new one wins, with a warning). If reflection or the move
  fails, the plugin stays in `plugins/<name>`; nothing is ever split. Consequences: never find other plugins' folders
  with `getDataFolder().getParentFile()` (that is `plugins/bbPlugins`): use `PluginFolders.serverPluginsFolder`.
  bStats is created inside `withStandardFolder`, so it keeps reading the server-wide `plugins/bStats` (and its opt-out).
- Startup message (`StartupMessage`, API 6): printed on `ServerLoadEvent` (every plugin enabled), or on the next tick
  when bbCore itself is enabled late (no event then). One row per `BambooPlugin` or plugin with `depend: [bbCore]`; the
  text is the plugin's `startupSummary()` (an exception shows nothing), a failure is `BambooPlugin#startFailure`, set in
  `onEnable`. Sent through the console sender, so colours become ANSI. When `stdout.encoding` can't encode ✔ ✖ ·, ASCII
  is used instead. `render()` is pure and unit-tested. `startup-message: false` brings back bbCore's one-line enable log.
- Holograms whose text depends on who reads it (API 8): one TextDisplay shows one text to all its viewers, so
  `OwnedHologram` is two `Hologram`s in one place: the owner's (not visible by default, `show(owner)`) and the
  others' (visible by default with the owner `exclude`d; or, not visible by default, shown per player). Hidden/shown
  state is per player session in Bukkit, so `HologramService` re-applies viewers and exclusions on join, and
  `spawnEntity` hides a new display from excluded players before it enters the world. Spawners (`others-lines`) and
  minions (`hologram.others`) use it for the "Owner: Steve" line; a spawner whose owner changes gets a new one.
- Manual reloads go through `BambooPlugin#reloadChecked()` (API 7): `FileWatcher.yamlErrors(dataFolder)` first, and
  `reloadAll()` only if no root .yml file is broken (Bukkit would load a broken config.yml as empty = all defaults).
  `ReloadCommand` (every `/<plugin> reload`) and `/bbcore reload all` (bbCore, then `modules().all()`, each in its
  own try/catch, one chat line each) use it.
- Disable order is reverse load order, so dependents disable before bbCore and can still use its writer thread.
- Memory after `/reload` (measured on Paper 1.20.6 with heap histograms): Paper's `EventExecutor.eventExecutorMap` is a
  static map from handler `Method` to an ASM-generated executor class, used when the listener class and the handler
  are both public, and never cleared: each reload left a full copy of every plugin (classes, Metaspace, everything
  the plugin instance reached). Handlers are package-private (Paper then uses `MethodHandleEventExecutor`, dropped
  with the listener), guarded by `ListenerCheck` in every module's `ReloadSafetyTest`. bStats' scheduler thread also
  held its plugin: `BambooCore` and `BambooPlugin` keep the `Metrics` and call `shutdown()` on disable. Result: 8
  reloads leave at most the last old copy (Paper keeps that one for any plugin), heap and Metaspace flat; before,
  each reload added ~6 MB heap and ~7 MB Metaspace for the Bamboo plugins alone. Idle footprint of all 8: ~7 MB heap,
  ~3.5 MB Metaspace.
- Anything two plugins need lives in bbCore (API 4): `BambooPlugin` owns `gui()` (gui.yml as a core `GuiConfig`),
  `reloadAll()` (config, messages, gui.yml, then the plugin's `onReload()`), the auto-reload `FileWatcher`
  (`setAutoReload`, stopped before `onBambooDisable`), `notifyAdmins` (`adminPermission()`) and `saveConfigAsync()`.
  Commands use `ReloadCommand`, `onNoArgsPlayer`, `ctx.knownPlayer`, `Players.onlineNames()`; per-player YAML files
  extend `PlayerFiles<T>`; shared messages (`player-unknown`, `admin.auto-reload*`) are in bbCore's messages.yml.
  Before adding a helper to a plugin, check whether it already exists in core or belongs there.

## GUI rules (core `gui` package)
- `BambooGui<P extends Plugin>`; one shared `GuiListener` for all Bamboo plugins.
- All clicks/drags touching a BambooGui are cancelled (NORMAL) and re-cancelled at HIGHEST. Bottom-inventory clicks are
  cancelled unless `allowPlayerInventoryClicks()`; even then MOVE_TO_OTHER_INVENTORY / COLLECT_TO_CURSOR are blocked.
- `open()`/`close()` called while a click handler runs are deferred one tick (`GuiManager.isDispatching()`).
  Use `navigate(() -> new X(...))` to switch menus.
- GUIs are tracked per player in `GuiManager` (avoids `getHolder()` block-state snapshots). On `PluginDisableEvent`
  the plugin's GUIs are closed first.
- Double-clicks never trigger button actions. Per-player click cooldown (`gui.click-cooldown-ms`).
- Standard pieces: `addBackButton(slot, () -> new Previous(...))`, `addCloseButton(slot)`, `fillEmpty(Material)` (AIR =
  no background), `ask(key, onInput, onCancel, placeholders...)` for chat prompts (closes the menu; reopen it in both
  callbacks). Themed menus use `gui().back(menu, slot)` / `close(menu, slot)` / `filler(menu, def)` / `costLines(price)`.
- Menus that show live data implement `SpawnerView`; `ViewUpdater` refreshes them at most once per second.

## Economy
- `Currency` interface; `CurrencyRegistry` holds built-ins (rebuilt on reload) + external (removed on owner disable).
- Vault classes are only touched through `VaultHook` after a presence check (no NoClassDefFoundError without Vault).
- `Price` = list of `Cost(currency, amount)`; parsed from list/map/number YAML; `[]` = free.
- `Transactions.purchase`: check all, withdraw all (refund partial on failure), run action, refund if action fails.
- `PriceEditorGui` (core) edits any Price in game; reuse it in every plugin.
- `Worth` (API 9, `core.worth()`): EssentialsX's `plugins/Essentials/worth.yml`, read straight from the file (no API,
  any load order; Essentials names like `rottenflesh`, old `'0'`/`'*'` data values and material names). bbCore loads it
  on enable and on its reload, checks the file every 5 s (modified time + length) and re-reads it async when it changed;
  a YAML error keeps the old prices. Plugins register `onChange(plugin, runnable)` (main thread; dropped once their
  plugin is disabled) to refresh what shows prices. It moved here from bbSpawners so every selling plugin reads it once.

## bbSpawners data model
- Source of truth: in-memory `SpawnerRegistry` (by pos / chunk / owner) + SQLite (`spawners.db`: spawners, storage,
  unlocks). NOT block PDC (global queries needed). Dirty spawners are flushed in one transaction every
  `storage.autosave-seconds` and synchronously on disable. Unlock changes are written immediately.
- Chunk load (next tick) validates the block, re-applies stats if `UpgradeConfig.revision()` changed, activates
  virtual ticking, shows the hologram. Chunk unload deactivates and removes the hologram.
- `SpawnerLifecycle` is the only place that creates/removes spawners and hands out stored contents.

## Rules / unlocks (the "customizable" core)
- `AccessRule(enabled, availability EVERYONE|PERMISSION|LOCKED, permission, scope PLAYER|CREDIT, price)` is used by
  every level (>=2), both features and every shop entry. `AccessService.purchase` order: check → consume credits →
  pay → mutate; rollback in reverse.
- Unlock ids: `level-<n>`, `virtual-storage`, `chest-link`, `shop-<entry>`; `UnlockRules` maps ids back to rules.
  `bbspawners.unlock.<id>` also unlocks (and never consumes credits).
- Levels: `LevelTrack` per mob (default + overrides). Stored levels above the max are clamped at read time, never
  rewritten. Costs are multiplied by stack size (configurable separately for levels and features).

## Spawning
- Normal mode: stats are written to the `CreatureSpawner`; vanilla spawns. Stack multiplies count/nearby up to caps,
  never below the level's own value. Delay writes are ordered (min/max preconditions).
- Virtual mode: `requiredPlayerRange = 0` turns vanilla off; `VirtualLootTicker` rolls `loot.yml` per mob
  (exact ≤256 mobs, normal approximation above), time-budgeted per pass, round-robin cursor.
- Chest link: player clicks Link, then opens the container (protection plugins decide). Delivery re-validates.

## Admin editor
- Edits mutate in-memory config objects immediately; `scheduleUpgradesSave/scheduleShopSave/saveSettings` debounce
  the disk write + re-apply by 1 s. Pending saves are flushed in `onBambooDisable`.

## bbBattlepass
- Source of truth: `passes.yml` (`PassStore`, not auto-updated, saved async after every edit) and
  `playerdata/<uuid>.yml` (`PlayerDataStore`, saved async after every change). Player progress = total XP per pass;
  levels are always recomputed from `XpCurve`, so curve edits never lose progress.
- Claims: `RewardService.tryClaim` checks state and currency availability, then **marks claimed + saves before giving**.
  Unknown/unavailable currency = claim refused (nothing marked), never a silent loss.
- Offline edits (`/bp xp|premium|reset` from console/stores) go through `PlayerDataStore.edit`; the cached copy is only
  released 10 s after its last write (`release`), because re-reading the file before the async write lands would
  overwrite the previous change.
- Premium = progress flag (purchase/command) OR the pass's permission (default `bbbattlepass.premium.<id>`), so the
  admin node is `bbbattlepass.give-premium`, never `bbbattlepass.premium.*`.
- `TrackMenu` is both the player menu and the admin reward editor (edit mode); pass and data are looked up on every
  build. `ProgressService` refreshes an open `TrackMenu` (found via `GuiManager`, not `getHolder()`) on XP changes.
- `Material.isItem()`/`isAir()` and `ItemStack` meta need a server in 1.20.6: keep that out of unit-tested code paths
  (`PassCodec.parseSpec` is the pure part of item parsing).

## bbCasino
- Game rules are pure Java in `engine/*` (no Bukkit; unit tested). Menus in `gui/game/*` extend `GameMenu`, which owns the
  bet bar and the round lifecycle: `startRound` (Bank.take + SessionManager.begin) → animate → `settle` (Bank.settle).
- **The outcome is decided before the animation starts.** Animations are `Timeline`s (frames + one final step) or a
  `Tickable` (Crash's flight) on the single shared `Animator` task. The final step settles; `finish()` skips the frames and
  runs it, so closing the menu, quitting and `/stop` all pay exactly once. Never put state needed for the result in frames.
- `Timeline.await(ready)` holds an animation until the player acts (blackjack and baccarat cards turned over by clicking,
  `click-to-reveal`). `finish()` ignores holds, so the final step must put every card face up itself. Blackjack holds
  before `REVEAL_HOLE` (the dealer plays only after the player has seen their cards) and before the next decision.
- `BambooGui.fillEmpty` only skips slots with *buttons*: menus fill the background first, then `put()` board items.
- Closing a menu fires `onClose` while the view still shows it, so `GameMenu` tracks `closed` itself (`isWatching()`).
- One round per player (`SessionManager`); `/casino` resumes it. Blackjack overrides `onClosedMidRound` to keep a hand
  waiting for a decision (timeout = stand all); everything else skips to the end. Crash: close = cash out now
  (instant-crash rounds stay lost).
- Money: `Bank` is the only place that withdraws/deposits. Every stake is in `ledger.yml` (`Ledger`) from withdrawal to
  settlement; settle closes the ledger entry **before** depositing; failed/offline deposits become `owed` (paid on join);
  stakes still open at startup become refunds. Whole-number currencies pay rounded down.
- Coinflip offers are escrowed stakes, not sessions. Both players' stakes are settled (winner: pot x (1 - tax), loser: 0);
  offers are refunded on expiry, creator quit and shutdown. The flip view opens for the creator only if they are idle.
- Slots: each visible cell is drawn independently from per-reel weights, so `SlotMath` computes the exact RTP by
  enumerating one line (symbols^reels) x lines, plus a DP for the scatter count. Payouts are multiples of the total bet.
  The jackpot pool gets its contribution and is taken at spin time; `JackpotStore` flushes every 5 s.
- Tests assert every shipped default (3 machines, wheel, 3 Plinko boards) keeps an RTP between 90% and 99%.
- Disable order: `sessions.endAll()` → `live.shutdown()` → `animator.finishAll()` → `coinflips.shutdown()` → flush
  jackpots/ledger → close `stats.db`. bbCore's GuiListener closes our menus on `PluginDisableEvent` *before* `onDisable`,
  which already settles instant games via `onClose`.
- Live tables (`live/*`): one `LiveTable` per shared game (`LiveWheel`, `LiveCrash`), a `Tickable` on the shared
  `Animator` while not IDLE. IDLE → BETTING (countdown) → PLAYING (result drawn at bets-close) → RESULT → IDLE. Live mode
  (`games.<game>.live.enabled`) lets the first bet open BETTING; `/casino live <game> start` opens it for everyone (an
  "event"); `Menus.open` sends players to the live view while `LiveTable.isOpen()`. Bets are ordinary `Stake`s (ledger),
  not `SessionManager` rounds: a player can bet live and play solo at once. Refunded on cancel, on quit during BETTING and
  on shutdown during BETTING; `finish()` during PLAYING settles everything (crash: cash out at the current multiplier).
  Views implement `LiveView` and are found with `guis().openOfType(LiveView.class)`; they only draw (`redraw` = full
  refresh on state changes and every second, `frame` = the moving parts). Live views extend `GameMenu` only for the bet
  bar and helpers (their `stake` stays null; `betLocked()` follows the table).
- Blackjack shoe: `PlayerShoe` per player (`BambooCasino.shoe`, dropped on quit) carries over between rounds; reshuffled
  when new/decks changed, at the cut card (or < 20 cards), and when the base bet goes up (`reshuffle-on-raise`: this is
  the anti-counting rule, don't remove it lightly). A real `Shoe` refills itself if it runs dry mid-round; stacked test
  shoes still throw. The menu counts cards drawn but not yet animated as still in the shoe.
- Crash growth: `ln m = speed·t + acceleration·t²/2` (`CrashMath.multiplierAt`); the crash point distribution is
  independent of it, so the curve never changes the RTP. Don't use `Math.clamp` with bounds that can cross (it throws;
  `crashPoint` used to on every instant crash when built by javac).

- Win flash (`gui/WinFlash`): a `Tickable` started from `GameMenu.tellResult` (every win, solo or live, while watching)
  and by the coinflip settle. Each frame is `refresh()` + repaint of the *blank-named panes*; named items and the
  buttons map are untouched. It stops when the menu closes, a new round starts (`roundRunning()`), or a newer flash
  replaces it (`GameMenu.flash`). Board items meant to stay put must have a name, not `" "`.

## bbStocks
- Pure Java in `market/PriceModel`, `PriceHistory`, `chart/*`, `portfolio/TradeMath`, `Portfolio` (unit tested); Bukkit
  in `Market` (the clock), `Broker` (money), `gui/*`, `command/*`.
- **Unpredictable on purpose.** Moves are geometric Brownian motion drawn at tick time (`SecureRandom`); news jumps are
  ±m with equal chance (mean-preserving). Never add mean reversion, floors/ceilings, or trades that move prices without
  thinking it through: each makes some future move predictable, and predictable = farmable money. The visible cost is
  that the median price sinks at about variance/2 a day while the mean stays put (documented in the README); `drift > 0`
  is the owner's opt-in to money creation.
- Trades: buy = charge (rounded up) then add shares; sell = remove shares (saved) then deposit (rounded down), undone
  if the deposit fails. Prices are read at click time, never cached in a menu.
- History: candles per minute (1500), hour (1500), day (800), each tick updating all three; a new candle opens at the
  previous close. Chart columns must be whole minutes; `PriceHistory.view` merges the finest level that divides the
  column and covers the span, aligned to the end of the current candle, and gives `before` (last close before the view,
  NaN = nothing older: hides the "older" arrow).
- Time: each stock has `moved`; a tick steps it by the real elapsed time (gaps over 10 minutes are replayed minute by
  minute, without broadcasts). Start-up replays the offline time (capped by `offline-days`); a first listing replays
  `listing-history-days` from the start price. Pausing freezes; resuming resets every clock to now.
- Files: `data/market.yml` (every tick) and `data/history/*.csv` (every 5 min) go through the market's own
  single-thread writer, so an older snapshot never lands after a newer one; `stop()` drains it, then writes
  synchronously. They live under `data/` because the auto-reload watcher only looks at `*.yml` in the plugin's root.
- Menus extend `StocksMenu`; `BambooStocks.refreshMenus()` calls `onTick()` (a refresh) on every open one after each
  tick. The tooltip charts use `█`/`▄` with "empty" cells as blocks in black: every character must have the same width,
  and a space is narrower than a block.

## bbPolls
- `poll/Poll` holds the rules and is pure (unit tested): one vote per player (sorted option indexes), `choices` limit,
  `changeVote`, results visibility (admins and ended polls always), tally/shares/winners (ties = several). Structural
  edits (options, choices, changeVote, showVoters) only in DRAFT; renames, icons, question, duration (moves `ends`),
  results, permission and rewards any time before the end.
- Votes are keyed by UUID (no double votes, changes possible); "anonymous" is in-game only. Rewards are given on the
  first vote of a player per poll (`rewarded` set, persisted), never on changes.
- `PollStore`: `data/polls/<id>.yml` + `data/state.yml` (next id: never reused). Snapshot on the main thread, write and
  delete on one ordered thread (so a late write can't resurrect a deleted poll); `PollService.tick` (every second)
  ends due polls, sends the ending-soon/periodic reminders and flushes; `close()` drains the thread.
- Menus extend `PollsMenu`; `BambooPolls.refreshMenus(poll)` redraws those showing it on every vote (live bars) and all
  of them every 20 s (time left). Announcements and reminders are BungeeCord chat components (`Chat`) that run
  `/polls view <id>` when clicked; their text comes from `messages().lines(...)`.

## bbMinions
- Yield is time-based and pure (`model/Production`, unit tested): `progress += elapsed / seconds` (fertilizer: the
  boosted part of the stretch counts `1 + bonus%`), whole harvests roll the type's drops into `Storage`. Full = stop and
  `progress = 0` (time spent full is lost) unless auto-sell sells it (at `rate`, into `earnings`). The same call runs
  every second for loaded minions and once for a stretch away (`away=true`: capped at `away.max-hours`), so watching a
  minion never changes its yield. `spots == 0` = no field = no farming; `-1` (never scanned) counts as fine.
- Visuals never affect yield: `MinionView` is a small armour stand (owner's head, dyed leather, the tier's hoe), a
  bbCore hologram and one `BlockDisplay` per usable field spot. All are non-persistent, spawned on chunk load (one tick
  later), removed on unload; stray tagged ones are swept on `EntitiesLoadEvent` unless a live view owns them. A harvest
  is shown by shrinking one crop and growing it back (display interpolation), particles and the crop's own break
  sound. Displays mean nothing to break or dupe: only the soil is real.
- The soil must already be there (the minion never makes farmland). Where crops go is `model/FieldPlan` (pure, unit
  tested), by the crop's vanilla rules (`model/Growth`, from `crop`): a spot needs air and soil from the type's `soil`,
  which `MinionCatalog` cuts down to what the crop grows on in vanilla (one console line lists what it ignored: the
  first minions.yml had dirt for wheat, to till it). Farmland crops need it wet with `field.needs-water`: water within
  4 blocks at the farmland's height or one above (`Field.wet`; water, bubble columns, water plants, waterlogged
  blocks). Sugar cane needs water (or frosted ice) right next to its soil (`Field.beside`). Cactus takes the
  checkerboard that fits the sand best, without a solid block or lava beside it. Melons and pumpkins: the edge rows are
  for fruit, then stem rows and fruit rows alternate inwards (rows along x, or along z if that fits the build better);
  each stem on wet farmland takes a free fruit spot beside it (farmland or `dirt`-tag soil; outer side first), shown as
  an attached stem facing its fruit. `usable` counts crops and stems with a fruit spot; `dry` and `cramped` (spots that
  only miss water or room) feed the status texts. `FieldPlan.capacity` is the most a perfect field gives (10 stems on
  5x5), shown as the field's size. Placed on top of a carpet, the minion goes into the carpet's block (the classic field: a
  carpet on a water block, farmland around, one lower) and stands on it (`getBoundingBox` height < 0.5). On first
  activation after placing, the found spots are planted one by one (3 ticks apart); on chunk load they appear grown.
  Hoe use and buckets near a field rescan it at once; otherwise every 15 s.
- Placement goes through `BlockPlaceEvent` (the item is a head) at HIGHEST/ignoreCancelled, so claim plugins decide
  first; the head is always cancelled and the item taken by hand (not in creative). Fields can't overlap at the same
  height (`Field.overlaps`); nothing can be placed in a minion's own block; farmland in fields doesn't fade, dry or get
  trampled (`field.protect-farmland`).
- Storage: `data/minions.db` (SQLite through bbCore's `SqlDatabase`, one thread): snapshots taken on the main thread,
  dirty ones every `autosave-seconds`, all on shutdown. Pick up refuses when the storage plus the minion don't fit in
  the inventory or unpaid auto-sell money can't be paid. A type removed from minions.yml leaves its minions saved
  and dormant.
- Upgrades (`model/Upgrade`): bought once per minion, then on/off; stored as `auto-sell:on,auto-block:off` (column
  `upgrades`, added to old databases; the old `auto_sell` columns are still written and read as a fallback) and on
  the item as a list (`minion-upgrades`; old items' `minion-auto-sell` still counts). Auto-smelt and auto-block are
  `Recipes` applied in `Production.store`: smelt 1 for 1, then pack the loose items already stored plus the new ones
  into blocks (so a full storage still packs, and stored items are never lost). Switching one on runs
  `Production.process` over the storage. `MinionService.useful` hides upgrades a crop can't use. Prices of what they
  make are derived when `sell.prices` lacks them (that list is ignored by the config updater, the recipes aren't:
  entries are turned off with `none`).
- Item filter: the minion stores what it throws away (`discarded`, column and item key `minion-discarded`), so a drop
  added to minions.yml later is kept. `Production` skips discarded drops before rolling them (by the raw drop, before
  smelting/packing; not counted as lost). Always at least one kept. Free unless `filter.price`: then it is the
  `ITEM_FILTER` upgrade (bought, never switched off, not on the upgrades page).
- Sell prices (`service/SellPrices`, unit tested): `sell.source` both/essentials/bbminions like bbSpawners'
  prices.yml, through bbCore's `Worth`. An upgrade product worth.yml doesn't list is priced from its ingredient's
  worth.yml price (recipes reversed, at most 3 deep) before falling back to `sell.prices`, so auto-smelt/auto-block
  never change a harvest's value. Everything that sells or shows a price (auto-sell rules, Sell all, the menu) uses it.
- Admin deletion: `/minions remove` (looked at: entity ray trace; `near`, `player`; bulk needs `confirm`) and the
  list's shift-right-click call `MinionService.remove` (no item, storage and earnings lost). Minions have nothing
  saved in the world, so unloaded ones are deleted at once. `/spawners remove` uses `SpawnerRemover`: block and data
  go together, one chunk per tick (loading it), then a flush; owners online are told.
- In this Bukkit version `Material#isBlock/isItem/isAir` need a server (registries): the file readers use
  `model/Materials`, which skips those checks when there is no server (unit tests).

## Verification tooling (session)
- Without the Spigot API, `javac` on the whole tree aborts on `switch` over unresolvable enums; check files one by
  one (`-implicit:none -sourcepath core:spawners`) to get body-level errors.
