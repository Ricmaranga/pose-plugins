# Bamboo plugins

**MOSTLY VIBECODED**

A family of Minecraft server plugins for **Spigot / Paper 1.20.6+** (Java 21), built on one shared library plugin.

| Plugin | Jar | Version | What it does | bStats |
|---|---|---|---|---|
| **bbCore** | `bbCore-1.0.0.jar` | 1.0.0 | Shared library every Bamboo plugin needs: menus, currencies, chat prompts, holograms, messages, config handling, storage, commands. Does nothing on its own. | 35284 |
| **bbSpawners** | `bbSpawners-1.0.0.jar` | 1.0.0 | Upgradable, stackable spawners with a GUI shop, levels, virtual loot storage, selling, chest output, per-player limits, store-only (Tebex) upgrades and a full in-game editor. | 35285 |
| **bbTrophies** | `bbTrophies-3.0.0.jar` | 3.0.0 | Collectible trophies: players unlock trophies and place them in a personal showcase GUI; admins design trophies in game. Successor of *Trophies 2.x* (imports its data). | 25989 |
| **bbBattlepass** | `bbBattlepass-1.0.0.jar` | 1.0.0 | Seasonal battle passes: players earn XP, level up and claim free and premium rewards; admins build passes and rewards in game. | — |
| **bbCasino** | `bbCasino-1.0.0.jar` | 1.0.0 | Casino games in animated menus: blackjack, roulette, slot machines (with progressive jackpots), baccarat, crash, wheel of fortune, plinko and player-vs-player coinflip. Crash-safe bets, stats and leaderboards. | — |
| **bbStocks** | `bbStocks-1.0.0.jar` | 1.0.0 | A stock market: players buy and sell shares of made-up companies whose prices move at random, with news, fees and live charts drawn in the menus. | — |
| **bbPolls** | `bbPolls-1.0.0.jar` | 1.0.0 | Server polls: admins make them in game, everyone votes in a menu with live result bars, click-to-vote announcements, reminders and optional vote rewards. | — |
| **bbMinions** | `bbMinions-1.0.0.jar` | 1.0.0 | Minions that farm crops on the field around them, also while nobody is near: storage to collect or sell, ten tiers, fertilizer, and auto-sell, auto-smelt and auto-block upgrades. | — |

---

## Contents

1. [Installation](#1-installation)
2. [Things every Bamboo plugin shares](#2-things-every-bamboo-plugin-shares)
3. [bbCore](#3-bbcore)
4. [bbSpawners](#4-bbspawners)
5. [bbTrophies](#5-bbtrophies)
6. [bbBattlepass](#6-bbbattlepass)
7. [bbCasino](#7-bbcasino)
8. [bbStocks](#8-bbstocks)
9. [bbPolls](#9-bbpolls)
10. [bbMinions](#10-bbminions)
11. [For developers](#11-for-developers)
12. [Troubleshooting and FAQ](#12-troubleshooting-and-faq)

---

## 1. Installation

### Requirements

| | |
|---|---|
| Server | Spigot or Paper **1.20.6 or newer** (the plugins are built against the 1.20.6 API) |
| Java | 21 |
| Required plugin | **bbCore** — every other Bamboo plugin declares `depend: [bbCore]` and will not start without it |

### Optional plugins

| Plugin | Used by | What it adds |
|---|---|---|
| Vault (or VaultUnlocked) + an economy plugin (EssentialsX, CMI, ...) | bbCore | The `vault` currency (money). Without it, money prices are shown as unavailable and can't be paid. |
| PlayerPoints | bbCore | The `playerpoints` currency. |
| PlaceholderAPI | bbCore | PlaceholderAPI placeholders inside any Bamboo message sent to a player, and the `custom:<key>` currencies (tokens, gems... from any plugin, see [Custom currencies](#custom-currencies)). |
| ViaVersion | bbCore, bbTrophies | Lets bbTrophies skip particle effects for old clients that can't render them. |
| WorldGuard, GriefPrevention, Lands, Towny | bbSpawners | Not hooked directly: bbSpawners runs after them and respects whatever they cancel (placing, breaking, opening containers). |

### Install

1. Stop the server.
2. Put `bbCore-1.0.0.jar` in `plugins/`, plus the plugins you want (`bbSpawners-1.0.0.jar`, `bbTrophies-3.0.0.jar`, `bbBattlepass-1.0.0.jar`, `bbCasino-1.0.0.jar`, `bbStocks-1.0.0.jar`, `bbPolls-1.0.0.jar`, `bbMinions-1.0.0.jar`).
3. Start the server. The jars stay in `plugins/`, and every Bamboo plugin keeps its files in its own folder inside **`plugins/bbPlugins/`**:

```
plugins/
├── bbCore-1.0.0.jar, bbSpawners-1.0.0.jar, ...
└── bbPlugins/
    ├── bbCore/        config.yml, messages.yml
    ├── bbSpawners/    config.yml, upgrades.yml, shop.yml, loot.yml, prices.yml, gui.yml, messages.yml, spawners.db
    ├── bbTrophies/    config.yml, messages.yml, trophies.yml, playerdata/<uuid>.yml
    ├── bbBattlepass/  config.yml, gui.yml, messages.yml, passes.yml, playerdata/<uuid>.yml
    ├── bbCasino/      config.yml, slots.yml, gui.yml, messages.yml, links.yml, ledger.yml, jackpots.yml, stats.db
    ├── bbStocks/      config.yml, stocks.yml, gui.yml, messages.yml, data/market.yml, data/history/, players/<uuid>.yml
    ├── bbPolls/       config.yml, gui.yml, messages.yml, data/polls/<number>.yml, data/state.yml
    └── bbMinions/     config.yml, minions.yml, gui.yml, messages.yml, data/minions.db
```

   **Coming from a version with `plugins/bbCore/`, `plugins/bbCasino/` and so on:** there is nothing to do. On the first start each plugin moves its old folder into `plugins/bbPlugins/`, with everything in it, and says so in the console. If both folders exist, the one in `bbPlugins` is used and the old one is left as it is (delete it once you've checked it). To go back to an older version, stop the server and move the folders back out of `bbPlugins` first.

4. Check `/bbcore modules` — it lists every Bamboo plugin that loaded — and `/bbcore currencies` to see which currencies are usable.

**Upgrading from Trophies 2.x:** leave `plugins/Trophies` where it is, add bbTrophies, start the server once (your trophies, player data, settings and customised messages are imported — see [5.9](#59-importing-from-trophies-2x)), then remove the old `Trophies` jar.

**Updating a Bamboo plugin:** replace the jar and restart. Your config files keep every value you set; new options are added automatically (see [2.3](#23-config-files-update-themselves)). Always update bbCore together with the other plugins: a plugin that needs a newer bbCore refuses to start and says so in the console.

---

## 2. Things every Bamboo plugin shares

These behaviours come from bbCore, so they work the same way in every Bamboo plugin.

### 2.1 Colours and formatting

Every text (messages, menu names and lore, holograms, item names) accepts:

- `&` colour codes: `&a`, `&l`, `&r`, ...
- Hex colours: `&#RRGGBB`, e.g. `&#FF8800Orange`
- `{placeholders}` listed next to each option, e.g. `{player}`, `{level}`
- PlaceholderAPI placeholders in messages sent to players (when PlaceholderAPI is installed)

### 2.2 messages.yml

Each plugin has a `messages.yml` with every text it sends.

- **`prefix`** at the top is inserted wherever a message contains `{prefix}`.
- **Disable a message** by setting it to `""`.
- **Several lines:** write a YAML list instead of a single string.
- **Shared messages** (`command.*`, `chat-input.*`, `economy.*`, `player-unknown`, `admin.auto-reloaded`, `admin.auto-reload-error`) live in bbCore's `messages.yml`. A plugin uses its own copy if you add the same key to its `messages.yml`, otherwise bbCore's (with the plugin's own `{prefix}`).
- A missing key shows `<missing: key>` in game, so a typo is easy to spot.

### 2.3 Config files update themselves

When a plugin update adds an option, it is added to your existing file **with its comment**, and your existing values are never changed. A file with a YAML error is never touched ("has a YAML error and was NOT updated" in the console).

Files where you add or delete entries on purpose are **not** auto-updated, so deleted entries don't come back: bbSpawners' `upgrades.yml`, `shop.yml`, `loot.yml`, bbTrophies' `trophies.yml`, bbBattlepass' `passes.yml`, bbCasino's `slots.yml` and bbStocks' `stocks.yml`. Map-like sections inside auto-updated files are protected the same way (bbCore's `currencies.items`, bbSpawners' `prices.yml` `prices` and `multipliers`, bbTrophies' `showcase.empty-slot.slots`, bbCasino's `games.wheel.segments` and `games.plinko.boards`).

### 2.4 Automatic reload (bbSpawners, bbTrophies, bbBattlepass, bbCasino, bbStocks, bbPolls, bbMinions)

With `auto-reload: true` (the default) in a plugin's `config.yml`, the plugin reloads by itself **2–4 seconds after you save any of its `.yml` files**. No reload command needed.

- Online admins get a chat message: *"Reloaded after you edited gui.yml."*
- A file with a **YAML error is not loaded**: the previous version stays in use, the console logs the error, and online admins see the file and line, e.g. *"gui.yml has a YAML error (line 12: mapping values are not allowed here)"*. Fix it and save again.
- The plugin's own saves (in-game editor) never trigger a reload.
- Deleting a file makes the plugin recreate it from the defaults.
- A change is only loaded once the file has stopped changing for one check, so an upload or an editor saving in steps is never read half-written.

bbCore itself does not auto-reload; use `/bbcore reload`. **`/bbcore reload all`** reloads bbCore and then every Bamboo plugin, with one line each in chat.

Reloading by hand works the same way, whether with `/<plugin> reload` or `/bbcore reload all`: the plugin's `.yml` files are checked first. If one has a YAML error, that plugin isn't reloaded and keeps its previous version, and you're told the file and the line. Without this check, Bukkit would load a broken `config.yml` as an empty file, putting every option back to its default.

### 2.5 Prices and currencies

Every price in every Bamboo plugin is a **list of costs**, all of which must be paid. Accepted formats:

```yaml
costs:                       # list form (recommended)
  - currency: vault          # money
    amount: 5000
  - currency: exp_levels
    amount: 10
costs:                       # map form
  vault: 5000
  item:diamond: 3
costs: 5000                  # shorthand: Vault money
costs: []                    # free
```

Currency ids: `vault`, `exp_levels`, `exp_points`, `playerpoints`, `item:<key>` and `custom:<key>` (both defined in bbCore's config) and any currency another plugin registers. Run `/bbcore currencies` for the live list.

Payments are all-or-nothing: every cost is checked first, then all are withdrawn; if anything fails afterwards, everything already taken is refunded.

### 2.6 Menus

- Items in Bamboo menus can never be taken out or put in (clicks and drags are blocked, including shift-click and double-click collect).
- Clicks faster than `gui.click-cooldown-ms` (bbCore config, default 150 ms) are ignored, so auto-clickers can't buy or upgrade many times in one burst.
- Double-clicks never trigger a button twice.
- Menus close safely when their plugin is disabled.

### 2.7 Chat prompts

Some admin actions ask you to type something in chat ("type the new name"). The typed text is hidden from public chat.

- Type `cancel`, `annulla` or `stop` to abort (configurable).
- A prompt expires after 60 seconds (configurable), so a forgotten prompt never swallows your next chat message.
- In bbTrophies' editor, cancelling or timing out reopens the menu you came from.

### 2.8 Metrics and update checks

- Each plugin reports anonymous usage to [bStats](https://bstats.org) with the ids in the table above. Server owners can opt out in `plugins/bStats/config.yml`.
- bbTrophies checks SpigotMC (resource 125457) for a newer version on startup. Turn all Bamboo update checks off with `update-checker: false` in bbCore's `config.yml`.

### 2.9 Operators and permissions

Bukkit gives operators **every permission that isn't explicitly denied**, including the dynamic ones below. In practice: ops bypass `LOCKED` and `PERMISSION` rules, have no spawner limit, get the highest sell multiplier, can place locked trophies and are premium in every battle pass. Test player-facing behaviour with a non-op account.

---

## 3. bbCore

bbCore is the foundation. Install it on every server that runs a Bamboo plugin; it has no gameplay of its own.

When the server has started, bbCore prints a summary in the console: its version and the server's, one line per Bamboo plugin with what it loaded (or why it didn't start), the currencies you can use in prices and the plugins it works with.

```
  _     _
 | |__ | |__     bbCore 1.0.0 · API 6
 | '_ \| '_ \    Paper 1.21.4 · Java 21
 | |_) | |_) |   2 Bamboo plugins ready in 412 ms, 1 failed to start
 |_.__/|_.__/    Files in plugins/bbPlugins/

  ✔ bbCasino      1.0.0  8 games, 3 slot machines
  ✖ bbPolls       1.0.0  failed to start: IllegalStateException: ... (error above)
  ✔ bbSpawners    1.0.0  124 spawners placed

  Currencies  vault (EssentialsX Economy), exp_levels,
              exp_points, playerpoints
  Hooks       PlaceholderAPI, ViaVersion
```

- A red ✖ means that plugin isn't running. Its error is further up in the console.
- `vault (no economy plugin)` in red means Vault is installed but no economy plugin (EssentialsX, CMI...) is registered with it, so money prices can't be paid.
- Consoles that can't show ✔ and · (some Windows and Docker setups) get `+`, `x` and `-` instead.
- Turn the summary off with `startup-message: false` in bbCore's `config.yml`.

### 3.1 Commands and permissions

| Command | Alias | Permission | What it does |
|---|---|---|---|
| `/bbcore` or `/bbcore help` | `/pcore` | `bbcore.admin` | Lists the sub-commands |
| `/bbcore version` | `v` | `bbcore.admin` | bbCore version, API version, server version |
| `/bbcore modules` | `plugins` | `bbcore.admin` | Every Bamboo plugin loaded, with versions |
| `/bbcore currencies` | `eco` | `bbcore.admin` | Every currency id, its name and whether it is usable right now |
| `/bbcore testcurrency <currency>` | `ctest` | `bbcore.admin` | In game: gives you 1 of the currency, takes it back, and shows your balance after each step (for custom currencies also what the placeholder prints). Use it after setting up a currency |
| `/bbcore reload` | `rl` | `bbcore.admin` | Reloads bbCore's config and messages: currencies, holograms, chat prompts, click cooldown, PlaceholderAPI hook |
| `/bbcore reload all` | `rl all` | `bbcore.admin` | Reloads bbCore, then every Bamboo plugin, as each one's own `/<plugin> reload` would. One line per plugin: reloaded (with how long it took), or not reloaded because a file has a YAML error, which also says the file and line. |

`bbcore.admin` defaults to op.

### 3.2 config.yml

| Option | Default | Meaning |
|---|---|---|
| `update-checker` | `true` | Check SpigotMC for new versions of Bamboo plugins on startup |
| `startup-message` | `true` | Print the Bamboo summary in the console once the server has started (see above) |
| `gui.click-cooldown-ms` | `150` | Ignore clicks in Bamboo menus faster than this, per player. `0` disables it |
| `chat-input.timeout-seconds` | `60` | How long a chat prompt waits (minimum 5) |
| `chat-input.cancel-words` | `cancel, annulla, stop` | Words that abort a prompt (case-insensitive) |
| `holograms.billboard` | `CENTER` | `CENTER` always faces the player; also `FIXED`, `VERTICAL`, `HORIZONTAL` |
| `holograms.view-range` | `0.5` | Multiplier of the vanilla entity view distance (1.0 ≈ 64 blocks) |
| `holograms.shadow` | `true` | Text shadow |
| `holograms.see-through` | `false` | Visible through blocks |
| `holograms.line-width` | `200` | Max line width before wrapping |
| `holograms.background` | `default` | `default` or an ARGB hex colour such as `'#80000000'` |
| `currencies.*` | | See below |

Holograms are text displays: they cost nothing while their chunk is unloaded, and leftovers from a crash are cleaned up when the chunk loads.

#### Currencies

```yaml
currencies:
  vault:                       # money through Vault
    enabled: true
    display-name: "Money"
    use-economy-format: true   # true = the economy plugin's own format, e.g. "$1,000.00"
    singular: "Coin"
    plural: "Coins"
    format: "&6{amount} {name}"
    icon: GOLD_INGOT           # shown in the in-game price editor
  exp_levels: { ... }          # XP levels
  exp_points: { ... }          # raw XP points
  playerpoints: { ... }        # only active when PlayerPoints is installed
  custom: {}                   # tokens, gems... from any plugin, see below; the id becomes custom:<key>
  items:                       # item currencies; the id becomes item:<key>
    diamond:
      material: DIAMOND
      display-name: "Diamonds"
      singular: "Diamond"
      plural: "Diamonds"
      format: "&b{amount} {name}"
      match-name: ""           # optional: require this exact display name (colour codes allowed)
      custom-model-data: 0     # optional: require this custom model data (0 = any)
```

- `vault`, `exp_levels`, `exp_points` and `playerpoints` can be turned off with `enabled: false`.
- Add as many item currencies as you like under `items:` (e.g. `token:` with `match-name: "&6Server Token"` → id `item:token`); delete an entry to remove it. Players pay with items from their inventory.
- Other plugins can register their own currencies; they appear in `/bbcore currencies` and can be used in every Bamboo price.

#### Custom currencies

**Vault and EssentialsX:** Vault holds no money itself. EssentialsX, CMI and other economy plugins register their money with Vault, so the `vault` currency *is* your EssentialsX balance. Vault carries one economy only, so tokens, gems or mob coins from other plugins (CoinsEngine, TokenManager...) need a custom currency.

A custom currency works with any plugin that has a PlaceholderAPI placeholder for the balance and console commands to give and take. You need PlaceholderAPI plus that plugin's expansion (check `/papi list`).

```yaml
currencies:
  custom:
    gems:                                       # id: custom:gems
      enabled: true
      plugin: CoinsEngine                       # optional: only available while this plugin is enabled
      balance: "%coinsengine_balance_raw_gems%" # the RAW (unformatted) placeholder
      take: "gems take {player} {amount} -s -sf"
      give: "gems give {player} {amount} -s -sf"
      whole-number: true
      verify: true
      display-name: "Gems"
      singular: "Gem"
      plural: "Gems"
      format: "&d{amount} {name}"
      icon: AMETHYST_SHARD
```

| Option | Default | Meaning |
|---|---|---|
| `enabled` | `true` | `false` removes the currency without deleting it |
| `plugin` | none | Name of the plugin behind it. The currency counts as unavailable while that plugin isn't enabled |
| `balance` | required | Placeholder for the player's balance. Use the plugin's *raw* one (`1234`, not `1.2k`). Colours, symbols and words around the number are ignored. `1,234`, `1.5k` and `1.2E7` are understood. European-style `1.234,56` is not |
| `take` / `give` | required | Command run from the console, without `/`. A list runs several commands. Placeholders: `{player}`, `{uuid}`, `{amount}` (plain number such as `1500` or `12.5`) |
| `whole-number` | `true` | Amounts are rounded up to whole numbers. `false` keeps two decimals |
| `verify` | `true` | After each command, read the balance again. The payment only counts if the balance changed by the full amount |
| `display-name`, `singular`, `plural`, `format`, `icon` | key name | Display, like the other currencies |

Then use the id in any price, for example `costs: [{currency: custom:gems, amount: 50}]`, or pick it in the in-game price editor. Check it first with `/bbcore testcurrency custom:gems`.

**Why `verify` matters:** bbCore can't see whether a command worked. A typo in the command (or a missing permission or plugin) just prints an error in the console. Without verification, a typo in `take` would hand out spawners for free, and a typo in `give` would take players' sold items and pay nothing. With `verify: true`:

- **Nothing changed after `take`:** the payment is refused (*"The payment failed. Nothing was charged."*), and the console says why.
- **Only part was taken after `take`:** that part is given back and the payment is refused.
- **Nothing arrived after `give`:** it counts as failed, so selling puts the items back. If only part arrived (e.g. the plugin caps balances), it counts as paid and the console logs a warning.

Only set `verify: false` if the plugin's placeholder updates a few seconds late. Otherwise every payment is refused even though the command worked. In that mode, a command that is not found still counts as failed, but a typo in the amount or player is not caught. `/bbcore testcurrency` shows which case you are in: the command works when you run it by hand, but the balance doesn't move during the test.

Commands run as the console, so the plugin's "you received / lost X" messages and console feedback still appear unless it has silent flags (CoinsEngine: `-s` for the player, `-sf` for the console). Check your plugin's documentation for the exact command and placeholder names.

### 3.3 messages.yml

The shared messages: `command.*` (no permission, usage, unknown command, player not found, help layout), `chat-input.*` (prompt footer, timeout, cancelled), `economy.*` (free, not enough money, currency unavailable), `player-unknown` (no such player has played here), `admin.auto-reloaded` / `admin.auto-reload-error` (sent to admins when a plugin reloads after a file edit), `price-editor.*`, and `core.*` for `/bbcore`. The prefix is `&8[&dBamboo&8] &r`.

---

## 4. bbSpawners

Spawners become something players buy, upgrade, stack and automate. Every number, price and rule is configurable in files or in game with `/spawners admin`.

### 4.1 How it works for players

#### Getting spawners

- **Shop:** `/spawners` opens the spawner shop. Pick a category, a spawner, a quantity (−/+ buttons in steps of 1, 8, 64; up to 64 at once), confirm. The price is per spawner × quantity, minus the [bulk discount](#bulk-discounts) when the admin set one (the menu shows the discount reached, the full price, and how many to buy for the next one).
- **Mining:** break a spawner with a valid pickaxe (Silk Touch by default) to get it back as an item that remembers its mob and level.
- **Dungeon spawners:** right-clicking a world-generated spawner adopts it as a level 1 spawner with no owner. The first player who upgrades or stacks it becomes its owner.
- **Admins:** `/spawners give <player> <mob> [level] [amount]`.

Spawner items show their mob and level (`&e{type} Spawner &7[Lv. {level}]`). Plain spawner items from other sources (creative pick-block, other plugins) are treated as level 1.

#### The spawner menu

Right-click a spawner to open its menu (only its owner can, unless `access.owner-only-menu: false`). Default layout:

| Slot | Button | Shows / does |
|---|---|---|
| 4 | **Info** (spawner) | Level, stack, owner, mode, current delay, mobs per spawn, activation range |
| 10 | **Stack** | Stack size and maximum; how to add more |
| 12 | **Upgrade** (XP bottle) | Current → next stats and the cost; click to upgrade. Changes to *locked*, *no permission*, *disabled* or *max level* (Nether Star with the final stats) as needed |
| 14 | **Virtual storage** | Buy the feature, or open the storage when you have it |
| 16 | **Chest link** | Buy, link or unlink an output container (needs virtual storage) |
| 22 | Close | |

The menu updates live while open (at most once per second).

#### Levels and upgrades

Each level sets the spawner's minimum/maximum delay, mobs per spawn, max nearby mobs, activation range, spawn range and storage slots. Upgrading charges the next level's cost, **× the stack size** by default (so stacking can't make upgrades nearly free). Levels can be store-only or rank-only; see [4.4](#44-unlocks-store-and-rank-upgrades).

#### Stacking

Right-click a spawner while holding an identical spawner item (same mob and, by default, same level) to add it to the stack. Sneak + right-click places the item as a new spawner instead. The maximum stack is 64 by default (`bbspawners.stack.<n>` raises it per player).

**What a stack changes:**

| | Normal spawner | With virtual storage |
|---|---|---|
| Mobs (or loot) per cycle | level value × stack, **capped at `stacking.max-spawn-count` (24)** — never below the level's own value | level value × stack, **no cap** |
| Delay between cycles | unchanged | unchanged |
| Activation range | unchanged | unchanged |
| Max nearby mobs | × stack, capped at `max-nearby-cap` (48), if `scale-max-nearby` | not used |
| Storage slots | not used | level slots × stack, if `capacity-scales-with-stack` |
| Upgrade cost | × stack, if `cost-scales-with-stack.levels` | same |

With the default levels (4–8 mobs per spawn), a normal spawner reaches the 24-mob cap at a stack of 3–6; beyond that, extra spawners only add capacity in virtual mode. Raise `max-spawn-count` (costs TPS) or lower `max-stack` if that matters on your server.

#### Virtual storage

A purchasable feature. Once active, the spawner **stops spawning real mobs** (no entities, no lag) and instead rolls the loot and XP the mobs would drop (from `loot.yml`) into a storage inside the spawner, every delay cycle.

- Production follows the spawner's level and stack, and by default only runs while a player is within the activation range, like vanilla.
- Production pauses while the storage is full (unless a linked chest can take it).
- **Storage menu:** shows everything inside as stacks, like a chest (200 bones = 64, 64, 64, 8), across pages.
  - Left-click: take that stack · Shift-left: take all of that item that fits · Right-click: sell all of that item
  - **Collect XP** gives the stored XP · **Sell all** sells every sellable item
  - **Upgrade storage** (chest minecart) buys the next [storage upgrade](#storage-upgrades): more slots without changing the spawner level · **Loot filter** (hopper) opens the filter
- Capacity is counted in slots (stacks), shown as *Used X/Y slots*: the level's `storage-slots` plus the storage upgrade's extra slots, × stack size (with `capacity-scales-with-stack`).
- **Loot filter:** a menu with every drop of the mob (from `loot.yml`), each one **kept** (green ✔) or **discarded** (red ✘). Click a drop to switch it; **shift-click** a kept drop to keep only that one (a sheep spawner that only makes mutton: shift-click Mutton). **Keep everything** turns the filter off. Discarded drops are never produced, so they never fill the storage or the linked chest. XP is always kept. A drop added to `loot.yml` later is kept until you turn it off. The filter is a feature (`features.filter` in upgrades.yml), free for everyone by default; it can be sold or locked like the others.
- Breaking a spawner that still holds items is refused by default (`items-on-break: BLOCK`) so nothing is lost; stored XP goes to the breaker.

#### Selling

Items in virtual storage sell for the prices in `prices.yml` or EssentialsX's `worth.yml` (see [prices.yml](#pricesyml)), paid in one currency (Vault money by default). Players with `bbspawners.sell.multiplier.<name>` get that multiplier (e.g. VIP ×1.25); the highest one they have applies.

#### Chest link

A second feature (requires virtual storage). Click **Chest link**, then open a container within 8 blocks of the spawner within 30 seconds. From then on the loot goes straight into that container; what doesn't fit stays in the spawner's storage. Right-click the button to unlink. Protection plugins decide whether you may open (and therefore link) a container.

#### Breaking

- Needs a pickaxe and Silk Touch by default; without a valid tool a player-placed spawner can't be broken at all (so a misclick can't destroy an investment).
- Only the owner can break a player-placed spawner (`bbspawners.bypass.owner` overrides).
- One spawner per break; **sneak** to take the whole stack.
- Items go straight into the inventory (overflow drops).
- Vanilla's 15–43 XP for breaking a spawner is removed, so placing and breaking can't farm XP.
- **The item keeps only the mob and level.** Virtual storage and chest link belong to the block and are lost when it is broken.

#### Other rules

- **Limits:** each player may own 50 spawners by default (a stack of 5 counts as 5). `bbspawners.limit.<n>` raises it, `bbspawners.limit.unlimited` removes it. Check with `/spawners limit`.
- **Explosions:** spawners survive explosions by default (`PROTECT`); can also drop or be destroyed.
- **Spawn eggs:** changing a spawner's mob with an egg is off by default (it would turn a cheap spawner into an expensive one).
- **Holograms** above each spawner show its mob, level, stack and, in virtual mode, storage, XP and what the stored items would sell for. With `holograms.mode: LOOK` (the default) a hologram appears only while you look at the spawner from up to 8 blocks away, only you see it, and it disappears 2 seconds after you look away. Anyone can read any spawner's hologram. Players who don't own the spawner see one more line, *Owner: Steve*.
- **Mobs without AI:** optional (`spawned-mobs.no-ai`) for mobs from normal bbSpawners spawners.

### 4.2 Commands

Main command `/spawners`, aliases `/spawner`, `/pspawners`. `/spawners` alone opens the shop (or shows help for the console).

| Command | Permission | What it does |
|---|---|---|
| `/spawners help` | — | Commands you may use |
| `/spawners shop` (`buy`) | `bbspawners.shop` | Open the shop |
| `/spawners info` | `bbspawners.info` | Details of the spawner you look at: mob, level, stack, owner, virtual, chest, storage, XP |
| `/spawners limit [player]` | `bbspawners.limit.check` (`.others` for others) | Owned spawners vs limit |
| `/spawners list [player] [page]` | `bbspawners.list` (`.others` for others) | Owned spawners with locations, 10 per page (works for offline players) |
| `/spawners give <player> <mob> [level] [amount]` | `bbspawners.admin` | Give spawner items (up to 2304) |
| `/spawners setlevel <level>` | `bbspawners.admin` | Set the level of the spawner you look at |
| `/spawners setstack <size>` | `bbspawners.admin` | Set its stack size |
| `/spawners remove` (`delete`) | `bbspawners.admin` | Delete the spawner you look at for good, block included. Nothing drops: no spawner item, no storage, no XP |
| `/spawners remove near [radius] [confirm]` | `bbspawners.admin` | Every spawner within the radius (default 16, at most 128). The first time it only says how many; add `confirm` to delete them |
| `/spawners remove player <name> [confirm]` | `bbspawners.admin` | Every spawner the player owns, wherever it is (works from the console). Spawners in unloaded chunks are deleted one chunk per tick, loading the chunk for it |
| `/spawners unlock <player\|uuid> <id> [amount]` (`grant`) | `bbspawners.admin` | Grant a locked upgrade, console-friendly (store command). Works for offline players |
| `/spawners lock <player\|uuid> <id>` (`revoke`) | `bbspawners.admin` | Remove an unlock (e.g. after a chargeback). Spawners already upgraded keep their upgrade |
| `/spawners unlocks <player\|uuid>` | `bbspawners.admin` | List a player's unlocks and credits |
| `/spawners admin` (`editor`) | `bbspawners.admin` | Open the in-game editor |
| `/spawners reload` (`rl`) | `bbspawners.admin` | Reload every file |

Tab completion only suggests commands and arguments you are allowed to use.

### 4.3 Permissions

| Permission | Default | Meaning |
|---|---|---|
| `bbspawners.player` | everyone | Parent of every normal-player permission below |
| `bbspawners.shop` | everyone | Open the shop |
| `bbspawners.info` | everyone | `/spawners info` |
| `bbspawners.use` | everyone | Open a spawner's menu (right-click) |
| `bbspawners.place` | everyone | Place spawners |
| `bbspawners.mine` | everyone | Mine player-placed spawners |
| `bbspawners.mine.natural` | everyone | Mine dungeon spawners |
| `bbspawners.stack` | everyone | Stack spawners |
| `bbspawners.limit.check` | everyone | See your own limit |
| `bbspawners.limit.check.others` | op | See other players' limits |
| `bbspawners.list` | everyone | List your spawners |
| `bbspawners.list.others` | op | List other players' spawners |
| `bbspawners.limit.unlimited` | op | No spawner limit |
| `bbspawners.eggchange` | op | Change a spawner's mob with a spawn egg (also needs `spawn-eggs.allow-type-change: true`) |
| `bbspawners.bypass.owner` | op | Open, upgrade and break other players' spawners |
| `bbspawners.admin` | op | Admin commands and the editor |

**Dynamic permissions** (give them to ranks with your permission plugin):

| Permission | Meaning |
|---|---|
| `bbspawners.limit.<n>` | Own up to `<n>` spawners (the highest one wins), e.g. `bbspawners.limit.200` |
| `bbspawners.stack.<n>` | Stack up to `<n>` per spawner (the highest one wins) |
| `bbspawners.sell.multiplier.<name>` | Use the sell multiplier `<name>` from `prices.yml` (the highest one wins) |
| `bbspawners.unlock.<id>` | Permanently have the unlock `<id>` (e.g. `bbspawners.unlock.level-5`) without using credits |
| any node you set as a rule's `permission` | Access to that level, feature or shop entry when its availability is `PERMISSION` (e.g. `bbspawners.shop.blaze` in the default shop) |

### 4.4 Unlocks: store and rank upgrades

Every level from 2 up, every storage upgrade, every feature and every shop entry have the same **rule**:

| Field | Values | Meaning |
|---|---|---|
| `enabled` | `true` / `false` | `false` = nobody can get it |
| `availability` | `EVERYONE` | Anyone who can pay the costs |
| | `PERMISSION` | Needs `permission` (empty = everyone) |
| | `LOCKED` | Must be unlocked first: by `/spawners unlock` (typically run by your store) or the permission `bbspawners.unlock.<id>` |
| `permission` | a node | Used by `PERMISSION` |
| `unlock-scope` | `PLAYER` | One unlock is permanent and covers all of the player's spawners |
| | `CREDIT` | One unlock = one use: each upgraded spawner (or each shop spawner bought) consumes one credit |
| `costs` | a price | In-game costs, charged **even after an unlock** (`[]` = free once unlocked) |

**Unlock ids:** `level-<n>` (e.g. `level-5`), `storage-<n>` (storage upgrade tier n), `virtual-storage`, `chest-link`, `filter`, `shop-<entry id>` (e.g. `shop-iron_golem`).

**Selling an upgrade on Tebex / CraftingStore:** set it to `LOCKED`, then make the store run, from the console:

```
spawners unlock {username} virtual-storage 1     # CREDIT scope: one spawner gets virtual storage
spawners unlock {username} level-5               # PLAYER scope: level 5 forever, on every spawner
spawners unlock {username} shop-iron_golem 3     # three Iron Golem spawners from the shop
```

Unlocks are saved immediately, work for offline players, and are logged in the console with who granted them. `spawners lock <player> <id>` takes an unlock back (permanent flag and all credits).

Purchases run in a safe order: check access → use credits → take payment → upgrade. If any step fails, the earlier ones are undone (credits returned, money refunded).

### 4.5 Files

#### config.yml

| Section / option | Default | Meaning |
|---|---|---|
| `auto-reload` | `true` | Reload when a file is saved ([2.4](#24-automatic-reload-bbspawners-bbtrophies-bbbattlepass-bbcasino)) |
| **`entities`** | | |
| `allowed` | `[]` | Empty = every mob that can exist in a spawner; otherwise only these |
| `blocked` | `ENDER_DRAGON, WITHER, ARMOR_STAND` | Never allowed (shop, placing, give) |
| **`item`** | | |
| `name`, `lore` | | Spawner item look. Placeholders `{type} {level} {max_level}` |
| `accept-vanilla-items` | `true` | Spawner items without bbSpawners data are treated as level 1 |
| **`mining`** | | |
| `enabled` | `true` | Player-placed spawners can be mined |
| `require-silk-touch` | `true` | |
| `allowed-tools` | all pickaxes | Empty = any tool |
| `drop-chance` | `100.0` | Percent chance per spawner to get the item |
| `owner-only` | `true` | Only the owner (or `bbspawners.bypass.owner`) can break a player-placed spawner |
| `drop-to-inventory` | `true` | Straight to the inventory (overflow drops); `false` = dropped on the ground |
| `sneak-breaks-whole-stack` | `true` | Sneak to break the whole stack at once |
| `prevent-vanilla-xp` | `true` | No vanilla XP for breaking spawners |
| `creative-drops` | `false` | Drop items when broken in creative |
| `protect-without-valid-tool` | `true` | Player-placed spawners can't be broken at all without a valid tool |
| **`natural-spawners`** | | World-generated spawners |
| `adopt` | `true` | Right-click registers it as level 1 without an owner |
| `mineable` · `require-silk-touch` · `drop-chance` | `true` · `true` · `100.0` | Mining rules for them |
| `claim-on-purchase` | `true` | First player who upgrades/stacks an unowned spawner becomes its owner |
| **`access.owner-only-menu`** | `true` | Only the owner (or bypass) can open and upgrade a spawner |
| **`stacking`** | | |
| `enabled` | `true` | |
| `max-stack` | `64` | Default max stack (`bbspawners.stack.<n>` raises it) |
| `require-same-level` | `true` | `false`: the item may have a higher level than the stack, never lower |
| `sneak-to-place` | `true` | Sneak + right-click places instead of stacking |
| `add-whole-hand` | `false` | `true`: one click adds every spawner in your hand |
| `max-spawn-count` | `24` | Cap on mobs per spawn for stacked normal spawners (TPS protection) |
| `scale-max-nearby` · `max-nearby-cap` | `true` · `48` | Scale the nearby-mob limit with the stack, up to this cap |
| **`limits`** | | |
| `enabled` | `true` | |
| `default` | `50` | Spawners a player may own |
| `count-stacked` | `true` | A stack of 5 counts as 5 |
| **`spawn-eggs.allow-type-change`** | `false` | Allow changing the mob with an egg (also needs `bbspawners.eggchange`) |
| **`explosions`** | | |
| `mode` | `PROTECT` | `PROTECT` = survive · `DROP` = break and may drop · `DESTROY` = break, no item |
| `drop-chance` | `50.0` | Per spawner in `DROP` mode |
| `protect-natural` | `false` | Also protect unadopted dungeon spawners |
| **`holograms`** | | |
| `enabled` · `height` | `true` · `1.6` | Height above the block |
| `mode` | `LOOK` | `ALWAYS` = every loaded spawner has a hologram everyone nearby sees. `LOOK` = a hologram exists only while a player looks at the spawner, and only that player sees it (see below) |
| `look-range` | `8` | `LOOK`: how far away (blocks, 1–32) looking at a spawner shows its hologram |
| `look-linger-seconds` | `2` | `LOOK`: how long it stays after the player looks away (0–60) |
| `lines` | 2 lines | Placeholders `{type} {level} {max_level} {stack} {storage_used} {storage_max} {xp} {value}` |
| `virtual-lines` | 1 line | Added for spawners with virtual storage |
| `others-lines` | `&7Owner: &f{owner}` | Added at the end for everyone but the owner. Spawners nobody owns don't show it; `[]` turns it off |
| `value-lines` | `&6Value &f{value}` | Added after `virtual-lines` for spawners with virtual storage, only while selling is enabled in `prices.yml` and its currency is available; `[]` hides it. `{value}` is the sell value of everything stored at the sell prices (`prices.yml` / `worth.yml`), **without** `bbspawners.sell.multiplier.*` (every player sees the same hologram), rounded down for whole-number currencies; `-` while selling is off |
| **`virtual-storage`** | | |
| `tick-interval` | `20` | How often (ticks) the loot timer runs |
| `require-player-nearby` | `true` | Only produce with a player within the activation range |
| `stop-when-full` | `true` | Skip loot rolls while full (and no linked chest can take it) |
| `max-ms-per-pass` | `5` | Time budget per run; the rest continues next run (TPS protection) |
| `capacity-scales-with-stack` | `true` | Slots = (level slots + storage upgrade slots) × stack |
| `items-on-break` | `BLOCK` | `BLOCK` = refuse until emptied · `DROP` · `GIVE` (to the breaker) · `DELETE` |
| `xp-on-break` | `GIVE` | Same choices, for stored XP |
| **`chest-link`** | | |
| `radius` | `8` | Max distance spawner ↔ container |
| `link-timeout-seconds` | `30` | Time to open the container after clicking *Link* |
| `containers` | chests, barrels, hoppers, shulker boxes | Linkable block types |
| **`spawned-mobs.no-ai`** | `false` | Mobs from normal bbSpawners spawners stand still |
| **`storage.autosave-seconds`** | `30` | Changed spawners are saved in batches this often (and always on shutdown) |
| **`shop`** | | |
| `quantity-steps` | `[1, 8, 64]` | Up to three −/+ steps in the quantity selector |
| `max-quantity` | `64` | Most spawners per purchase |

#### upgrades.yml

```yaml
cost-scales-with-stack:
  levels: true        # upgrading a stack of 10 costs 10x
  features: false     # virtual storage / chest link / filter are bought once per block
  storage: true       # storage upgrades cost x stack (their slots are x stack too)

tracks:
  default:            # used by every mob
    '1':              # level 1: stats only (no rule, everyone starts here)
      min-delay: 200        # ticks (20 = 1 second)
      max-delay: 800
      spawn-count: 4        # mobs per spawn (before stacking)
      max-nearby: 6         # spawning stops while this many of the mob are nearby
      player-range: 16      # activation range in blocks
      spawn-range: 4        # how far from the block mobs appear
      storage-slots: 9      # virtual storage capacity (before stacking)
    '2':
      min-delay: 180
      ...
      enabled: true         # the rule (see 4.4)
      availability: EVERYONE
      permission: ''
      unlock-scope: PLAYER
      costs:
        - currency: vault
          amount: 5000
  BLAZE:              # optional: a track named after a mob gives it its own levels and prices
    ...

features:
  virtual-storage: { enabled, availability, permission, unlock-scope, costs }
  chest-link:      { ... }
  filter:          { ... }  # the loot filter; free for everyone by default

storage-upgrades:     # bought from the storage menu, separately from the level
  '1':
    extra-slots: 9    # TOTAL extra slots at this tier, on top of the level's storage-slots
    enabled: true     # + the usual rule fields; unlock id storage-1
    availability: EVERYONE
    permission: ''
    unlock-scope: PLAYER
    costs:
      - currency: vault
        amount: 10000
  '2': { extra-slots: 27, ... costs 30000 }
  '3': { extra-slots: 54, ... costs 75000 }
```

The default track ships five example levels: level 4 costs money **and** XP levels, level 5 is store-only (`LOCKED`), virtual storage and chest link are store-only one-spawner credits, and the filter is free. Add, remove and change levels freely; spawners above a removed level are shown and treated as the new maximum (their stored level is not rewritten).

##### Storage upgrades

Storage upgrades give a virtual spawner more slots without changing its level (the level's `storage-slots` already grow with each level; this is on top). Tiers are bought in order from the storage menu, at most one tier per click, and need virtual storage.

- `extra-slots` is the **total** extra at that tier, not added to the previous one: with the defaults, a level 1 spawner (9 slots) at tier 2 has 9 + 27 = 36 slots, × stack size with `capacity-scales-with-stack`. A tier can't have fewer slots than the one before.
- Each tier has its own rule and costs (unlock id `storage-<n>`), so you can, for example, make tier 3 store-only. Costs are × stack size with `cost-scales-with-stack.storage`.
- An upgrades.yml from before storage upgrades has no `storage-upgrades` key and uses the three default tiers above. `storage-upgrades: {}` turns storage upgrades off (the button disappears).
- Removing a tier: spawners that bought it keep the highest tier left (their stored tier isn't rewritten).
- Like virtual storage and the other features, the storage tier and the filter belong to the **block**: a broken spawner's item doesn't carry them.
- In game: `/spawners admin` → **Storage upgrades**: add a tier (9 more slots than the last, disabled and free until you edit it), remove the last one, or click one to change its extra slots (left +9, right −9, shift-left to type) and its rule.

#### shop.yml

```yaml
title: "&8Spawner Shop"
rows: 3
categories:
  passive:                       # category id
    title: "&8Passive mob spawners"
    icon:                        # a menu item (see "Menu items" below); {count} = spawners in it
      slot: 11
      material: PIG_SPAWN_EGG
      name: "&aPassive mobs"
      lore: [ "&8{count} spawners", "&eClick to browse" ]
    entries:
      pig:                       # entry id: unique across ALL categories (unlock id shop-pig)
        entity: PIG
        level: 1                 # level of the spawner sold
        slot: 0                  # order inside the category (-1 = end)
        enabled: true            # + the usual rule fields
        availability: EVERYONE
        permission: ''
        unlock-scope: PLAYER
        costs:                   # per spawner; multiplied by the quantity bought
          - currency: vault
            amount: 10000
        bulk-discounts: []       # optional: this entry's own discounts ([] = none), replacing the shop's
bulk-discounts:                  # optional: for every entry without its own list
  - { min: 5,  percent: 5 }
  - { min: 16, percent: 10 }
  - { min: 64, percent: 15 }
```

##### Bulk discounts

Buying several spawners at once can cost less. Each tier is a quantity (`min`, 2 or more) and a percent off (0–100, decimals allowed). **The best tier reached applies to the whole purchase**: with the tiers above, 20 spawners at $10,000 each cost $180,000 (10% off all 20), not 4 at full price plus 16 discounted. The discount applies to every cost of the entry (money, XP, tokens…); whole-number currencies are rounded up as always.

- The top-level `bulk-discounts` list is for the whole shop. An entry with its own `bulk-discounts` list uses that instead; `bulk-discounts: []` in an entry means no discount for it.
- In game: `/spawners admin` → **Shop** → **Bulk discounts** (bottom right) for the shop's list, or the gold nugget in an entry's editor for its own. Left-click a tier to change its percent, right-click to change its quantity, shift-right-click to remove; **Add a discount** asks for the quantity, then the percent. In an entry, **Give this entry its own discounts** starts from a copy of the shop's list, and **Use the shop's discounts again** (shift-right-click) deletes the entry's list.
- Tiers above `max-quantity` (config.yml) can never be reached, so the purchase menu doesn't suggest them.
- No discounts are set by default. An older shop.yml simply has no `bulk-discounts` key; the editor adds it.
- `credit` unlocks (`LOCKED` + `CREDIT`) still use one credit per spawner; the discount only changes the price.

The default shop has passive (pig, cow, chicken, sheep), hostile (zombie, skeleton, spider, creeper) and special categories, the last with a rank-only Blaze (`PERMISSION` with `bbspawners.shop.blaze`) and a store-only Iron Golem (`LOCKED`, `CREDIT`).

#### loot.yml

What virtual storage produces, **per mob "spawned"**. 26 mobs are preset with vanilla values (no Looting); unlisted mobs use `default`.

```yaml
default:
  xp: 1
  drops: []
ZOMBIE:
  xp: 5                       # a number or a range like "1-3"
  drops:
    - { material: ROTTEN_FLESH, amount: 0-2, chance: 100 }   # chance = percent per mob
    - { material: IRON_INGOT,   amount: 1,   chance: 2.5 }
```

Preset: zombie, husk, drowned, zombified piglin, skeleton, stray, wither skeleton, spider, cave spider, creeper, enderman, blaze, slime, magma cube, witch, guardian, silverfish, pig, cow, mooshroom, chicken, sheep, rabbit, squid, glow squid, iron golem. Each mob is rolled individually for up to 256 mobs at a time; above that the totals are approximated statistically, so huge stacks stay cheap to compute.

#### prices.yml

```yaml
enabled: true
currency: vault            # any currency id
source: both               # where item prices come from: both | essentials | bbspawners
multipliers:               # bbspawners.sell.multiplier.<name>; the highest one applies
  vip: 1.25
  mvp: 1.5
prices:                    # price per single item; unlisted or 0 = can't be sold, only taken
  ROTTEN_FLESH: 0.5
  IRON_INGOT: 8
  ...
```

39 drops are priced by default.

**Using EssentialsX's worth.yml.** `source` decides where each item's price comes from:

| `source` | Price of an item |
|---|---|
| `both` (default) | EssentialsX's `worth.yml` when it lists the item, otherwise the `prices` list |
| `essentials` | Only `worth.yml`. The `prices` list is ignored; items worth.yml doesn't list can't be sold |
| `bbspawners` | Only the `prices` list |

With `worth.yml`, `/sell` and spawner storage pay the same for every item, and you keep one price list. bbCore reads `plugins/Essentials/worth.yml` directly for every Bamboo plugin that sells (bbSpawners and bbMinions, which has the same `source` option), so it works in any load order and doesn't need EssentialsX's API. EssentialsX writes that file on `/setworth`. bbCore checks it every 5 seconds and re-reads it in the background when it changed; bbSpawners then refreshes the storage values on holograms and menus. A YAML error in worth.yml keeps the previous prices. Both EssentialsX's names (`rottenflesh`, nested `'0'` data values from old files) and material names (`ROTTEN_FLESH`) are understood. Without EssentialsX, `both` simply uses the `prices` list. The console says at startup how many prices came from worth.yml.

`currency` and `multipliers` stay in prices.yml either way, so the sell currency and VIP multipliers still apply. `prices.yml` gets new options added automatically, but price and multiplier entries you deleted stay deleted.

#### gui.yml

Every player menu, every button and every text in them. Each button is a **menu item**:

```yaml
upgrade:
  slot: 12
  material: EXPERIENCE_BOTTLE   # or "head-<base64 texture>" for a custom head
  name: "&aUpgrade to level {next_level}"
  lore:
    - "&7Cost{stack_note}:"
    - "{costs}"                 # multi-line placeholders expand into several lines
  glow: true
  amount: 1
  custom-model-data: 0
```

Menus can also set `title`, `rows` and `filler` (the background pane; `AIR` for none). Contents:

| Menu | Buttons | Placeholders |
|---|---|---|
| `spawner-menu` | `info`, `stack`, `upgrade`, `upgrade-locked`, `upgrade-no-permission`, `upgrade-disabled`, `upgrade-max`, `storage-open`, `storage-buy` / `-locked` / `-no-permission` / `-disabled`, `chest-link`, `chest-link-buy` / `-locked` / `-no-permission` / `-disabled` / `-requires`, `close`; option `show-disabled-features` | `{type} {level} {max_level} {stack} {max_stack} {owner} {mode} {storage_used} {storage_max} {xp} {chest}`, current stats `{min_delay} {max_delay} {mobs} {range} {nearby} {slots}`, next level `{next_level} {next_min_delay} {next_max_delay} {next_mobs} {next_range} {next_nearby} {next_slots}`, plus `{costs} {stack_note} {unlock} {credits}` |
| `storage-menu` | `item` (every stored stack), `back`, `info`, `collect-xp`, `sell-all`, `upgrade` / `upgrade-max` (storage upgrades; hidden without tiers), `filter` (open it) / `filter-buy` | items: `{item} {amount}` (total stored) `{stack_amount}` (this stack) `{value}`; others: `{storage_used} {storage_max} {xp} {levels}`; upgrade: `{tier} {max_tier} {slots} {next_tier} {next_slots} {costs} {status} {unlock} {credits}`; filter: `{kept} {discarded}`; filter-buy: `{costs} {status} {unlock} {credits}` |
| `filter-menu` | `kept`, `discarded` (one per drop of the mob), `back`, `keep-all` | `{item}` |
| `shop-menu` | `close` (categories come from shop.yml) | |
| `shop-category` | `entry`, `back`; option `icons` (`HEAD` or `EGG`) | `{type} {level} {max_level} {costs} {status} {unlock} {credits}` |
| `shop-purchase` | `preview` (stack size shows the quantity), `confirm`, `back`; texts `discount-line`, `next-discount-line` (`""` hides them) | `{type} {level} {amount} {costs}` (total after the bulk discount, followed by the discount reached and the next one) `{full_costs}` (total without discount) `{discount}` (percent, `0` if none) `{unit_costs}`; the discount lines take `{percent} {min} {was}` |

The admin editor is not themed by gui.yml.

##### Mob heads in the shop

With `shop-category.icons: HEAD` (the default) each spawner in the shop shows its mob's head instead of the spawn egg. The heads come from `mob-heads` at the end of gui.yml, one value per mob:

| Value | Example | |
|---|---|---|
| A head block | `ZOMBIE_HEAD`, `SKELETON_SKULL`, `WITHER_SKELETON_SKULL`, `CREEPER_HEAD`, `PIGLIN_HEAD`, `DRAGON_HEAD` | The vanilla heads |
| A player name | `MHF_Pig` | That player's skin. Mojang's official `MHF_` heads are preset for pig, cow, chicken, sheep, mooshroom, squid, ocelot, villager, iron golem, spider, cave spider, enderman, blaze, ghast, slime, magma cube and zombified piglin, and their skins are built into the plugin, so they work instantly and offline |
| A texture URL or base64 value | `http://textures.minecraft.net/texture/…` or the *Value* from minecraft-heads.com | Any custom head, e.g. for husks, witches or guardians |
| `EGG` | | The spawn egg |

- **Unlisted mobs:** a mob that isn't listed shows its spawn egg.
- **Custom icons:** a custom `icon` on a shop.yml entry always replaces the head.
- **Changing or removing a head:** set the value to `EGG` instead of deleting the line. gui.yml updates itself, so a deleted default comes back.
- **Other player names:** any other player name's skin has to be looked up from Mojang once. Mojang refuses bursts of lookups (HTTP 429), so they run one at a time in the background, 1.5 seconds apart, and a failed one is retried after 10 seconds and again after 1 minute. The result is saved in `plugins/bbPlugins/bbSpawners/cache/heads.yml`, so restarts and Mojang outages don't matter after that. Until a skin arrives the shop shows the spawn egg, and open shop menus switch to the head when it arrives. If a name still can't be found (no internet, typo, rate limit), the console says so once and the egg stays; `/spawners reload` tries again. A texture URL or base64 value never needs a lookup. Deleting the cache file looks everything up again.

#### messages.yml

Sections: `spawner`, `place`, `mining`, `limits`, `stack`, `access`, `upgrade`, `features`, `chest-link`, `eggs`, `storage`, `sell`, `shop`, `info`, `list`, `give`, `unlock`, `unlock-names` (friendly names for unlock ids), `admin`. Prefix `&8[&eSpawners&8] &r`.

**Translating mob and item names:**

```yaml
entity-names:
  ZOMBIE: "Zombi"
material-names:
  ROTTEN_FLESH: "Carne marcia"
```

#### spawners.db

SQLite database with the spawners (position, mob, level, stack, owner, features, linked chest, storage tier, filter and its discarded drops), their storage contents and XP, and player unlocks. Columns added by newer versions are added to an existing database automatically on startup. Don't edit it while the server runs. Changed spawners are written in one batch every `storage.autosave-seconds` and on shutdown; unlocks are written immediately.

### 4.6 The in-game editor (`/spawners admin`)

Every change applies to the running server at once and is saved to the file about a second later.

| Menu | What you can do |
|---|---|
| **Levels & upgrades** | The default track plus per-mob tracks. **Add a per-mob track** (e.g. Blaze with its own levels and prices). The two *cost scales with stack size* switches |
| A track's levels | **Add a level** (copies the top level) · **Remove the top level** |
| A level | Every stat: left-click +, right-click −, shift = ×10, Q = type an exact value. From level 2 on: the rule buttons — enabled, availability, permission, unlock scope, **costs** (bbCore's price editor: add a cost in any currency, change amounts, remove costs) |
| **Storage upgrades** | The storage tiers: add a tier, remove the last one, and per tier its extra slots and rule. See [Storage upgrades](#storage-upgrades) |
| Features | Virtual storage, chest link and loot filter: their rule and costs |
| **Shop** | Categories → entries (including disabled ones). Add an entry (pick a mob), set the level sold, its rule and price, its own [bulk discounts](#bulk-discounts), or delete it. **Bulk discounts** (bottom right) edits the shop-wide discounts. **New entries start disabled and free**, so nothing is given away before you set a price. Categories, icons and titles are edited in shop.yml |
| **Settings** | Toggles for the most common config.yml switches: stacking, same-level stacking, holograms, limits, limits count stacks, Silk Touch, owner-only breaking, owner-only menu, drop to inventory, sneak breaks whole stack, adopt / mine dungeon spawners, spawn-egg mob change, virtual storage needs a player nearby / pauses when full / scales with stack, mobs without AI |
| **Reload files** | Same as `/spawners reload` |

### 4.7 For developers: API and events

```java
SpawnersAPI api = Bukkit.getServicesManager().load(SpawnersAPI.class);

Optional<SpawnerInfo> info = api.getSpawner(block);     // pos, type, level, maxLevel, stack, owner, virtualStorage, chestLink
List<SpawnerInfo> owned    = api.getSpawners(playerUuid);
ItemStack item             = api.createSpawnerItem(EntityType.ZOMBIE, 3, 1);  // same item the shop gives
int max                    = api.getMaxLevel(EntityType.ZOMBIE);
int limit                  = api.getLimit(player);
int count                  = api.getCount(playerUuid);
boolean unlocked           = api.hasUnlock(playerUuid, "virtual-storage");
api.grantUnlock(playerUuid, "level-5", 1);              // same as /spawners unlock
```

All methods: main thread only. Add `softdepend: [bbSpawners]` (or `depend`) to your plugin.yml.

Events (package `it.bamboo.spawners.api.event`). Every event is **cancellable**, fires **before** the change, and carries `getSpawner()` (a `SpawnerInfo`) and `getPlayer()` (null when no player is involved):

| Event | When | Extra |
|---|---|---|
| `SpawnerPlaceEvent` | A spawner is placed | |
| `SpawnerBreakEvent` | A spawner (or part of a stack) is broken | `getAmount()` |
| `SpawnerStackEvent` | Spawners are added to a stack | `getAdded()` |
| `SpawnerUpgradeEvent` | A level, storage tier or feature is bought, before payment | `getType()` (`LEVEL`, `VIRTUAL_STORAGE`, `CHEST_LINK`, `STORAGE`, `FILTER`), `getFromLevel()`, `getToLevel()` (the same for everything but `LEVEL`) |
| `SpawnerPurchaseEvent` | Spawners are bought in the shop, before payment | `getEntryId()`, `getQuantity()` |
| `VirtualLootGenerateEvent` | A virtual spawner produces loot (player is null) | `getLoot()` (editable `Map<Material, Long>`), `getXp()` / `setXp()` |

---

## 5. bbTrophies

Collectible trophies for your server. Admins design trophies in game; players unlock them (through your quests, events, store, other plugins via commands...) and place them in a personal **showcase**. Version 3.0.0 is the successor of Trophies 2.0.1 and continues its SpigotMC page and bStats.

### 5.1 How it works for players

- `/trophies` opens your **showcase**: one slot per trophy position (3 rows by default).
- Each trophy slot shows one of three states:
  - **Locked** — not unlocked yet: a barrier (or the trophy's own locked block) named *✖ Locked*.
  - **Available** — unlocked (or "always placeable") but not placed yet: the slot's glass pane with the trophy's name, glowing, *"Trophy Available! Click to place"*.
  - **Placed** — the trophy itself (its block or custom head, name and lore) with *✔ Placed*.
- Slots without a trophy show coloured glass panes (*— Empty —*).

**Placing a trophy** needs the physical trophy item, which an admin gives with `/trophies give` (that also unlocks it). Any of these places it and uses up one item:

1. Drop the item from your cursor onto any slot of your open showcase.
2. Shift-click the item in your inventory while the showcase is open.
3. Click an *Available* slot while carrying the item.
4. Click the item in your normal inventory screen (E) — it goes straight into your showcase.

On placement, a sphere of particles in the trophy's colour appears around the player (visible to players within 50 blocks).

**Rules:**

- A trophy in *Unlock required* mode must be unlocked first (`bbtrophies.bypass-unlock` skips this); in *Always placeable* mode anyone with the item can place it, and placing also unlocks it.
- A trophy can only be placed once per player.
- Trophy items can't be put into chests or other containers (click, shift-click, number keys, off-hand key or drag), but one already inside can be taken out.
- `/trophies player <name>` (with permission) shows another online player's showcase, read-only.

### 5.2 Commands

Main command `/trophies`, aliases `/trophy`, `/tr`, `/trofei`.

| Command | Permission | What it does |
|---|---|---|
| `/trophies` | `bbtrophies.use` | Open your showcase (the console gets help) |
| `/trophies help` | — | Commands you may use |
| `/trophies player <name>` (`view`) | `bbtrophies.viewothers` | View an online player's showcase (read-only) |
| `/trophies unlock <player> <trophy_id>` | `bbtrophies.unlock` | Unlock a trophy for an online player (console OK) |
| `/trophies give <player> <trophy_id>` | `bbtrophies.give` | Give the trophy item and unlock it; drops at their feet if the inventory is full (console OK) |
| `/trophies admin` (`editor`) | `bbtrophies.admin` | Open the editor |
| `/trophies purge <player>` | `bbtrophies.admin` | Wipe a player's unlocked and placed trophies, after a confirmation screen (works for offline players) |
| `/trophies reload` (`rl`) | `bbtrophies.admin` | Reload config.yml, messages.yml and trophies.yml |

Trophy ids are case-insensitive in commands and tab-complete.

### 5.3 Permissions

| Permission | Default | Meaning |
|---|---|---|
| `bbtrophies.use` | everyone | Open your own showcase |
| `bbtrophies.viewothers` | op | View other players' showcases |
| `bbtrophies.unlock` | op | `/trophies unlock` |
| `bbtrophies.give` | op | `/trophies give` |
| `bbtrophies.bypass-unlock` | op | Place trophies without having unlocked them |
| `bbtrophies.admin` | op | Editor, reload, purge; includes `viewothers`, `unlock` and `give` |

> Coming from Trophies 2.x: the nodes were `trophies.*`. Update any groups that had them in your permission plugin.

### 5.4 The editor (`/trophies admin`)

| Menu | What you can do |
|---|---|
| **Manage Trophies** | Every trophy sorted by slot (ID, slot, material, mode). Left-click to edit, **shift-click to delete**, emerald to **create** a trophy (gets a unique ID and the first free slot) |
| Trophy editor | **Name** (typed in chat) · **Showcase slot** (layout picker: yellow = current, red = taken, green = free) · **Display block** (material picker) · **Lore** (typed line by line, `done` to finish) · **Particle colour** (16 presets or typed `R,G,B`) · **Placement mode** (*Unlock required* ↔ *Always placeable*) · **Trophy ID** (read-only) · **Locked block** · **Delete** (shift-click the TNT) |
| Material picker | Every item, page by page, or **search by name**. For the display block: **custom head** (paste a Base64 texture; `clear` removes it). For the locked block: **use config default** |
| **Showcase Settings** | Rows (1–6; can't shrink below a trophy's slot), title, empty-slot block, locked-slot block. Saved to config.yml at once |
| **View Player Showcase** | Online players: click to view their showcase, shift-click to purge their trophies, or search a name |

### 5.5 config.yml

```yaml
auto-reload: true

showcase:
  title: "&6✦ &d&lTrophies Showcase &r&6✦"
  rows: 3                          # 1-6
  empty-slot:
    name: "&7— Empty —"
    material: GRAY_STAINED_GLASS_PANE   # for slots without their own colour below
    slots:                         # optional block per slot number
      '0': RED_STAINED_GLASS_PANE
      '1': BLUE_STAINED_GLASS_PANE
      ...                          # 54 entries, a rainbow pattern by default
  locked-slot:
    material: BARRIER              # a trophy can set its own in the editor
    name: "&c✖ Locked"
    lore:
      - "&7This trophy has not been"
      - "&7unlocked yet."
  unlocked-slot-glow: true         # glint on available (unlocked, not placed) trophies

particles:
  enabled: true
  min-client-protocol: 757         # skip older clients (needs ViaVersion); 0 = everyone
  duration-seconds: 4
  sphere-radius: 1.5
  particles-per-tick: 15           # every 2 ticks
```

Protocol numbers: 767 = 1.21 · 766 = 1.20.5/6 · 765 = 1.20.3/4 · 764 = 1.20.2 · 763 = 1.20/1.20.1 · 762 = 1.19 · 757 = 1.18.

Per-slot colours you delete stay deleted (that section is not auto-updated). In the default config every slot has its own colour, so `empty-slot.material` only matters for slots you remove from the list.

### 5.6 trophies.yml

Written by the editor; you can also edit it by hand (it auto-reloads). Same format as Trophies 2.x.

```yaml
trophies:
  0b7c2f6e-...:                    # trophy id (the editor uses a random UUID)
    name: "&6Gold Cup"
    slot: 4                        # showcase slot (0 = top left)
    material: GOLD_BLOCK
    lore:
      - "&7Won the summer event"
    custom-head-texture: null      # Base64 texture: the trophy shows as that head
    particle-color: { r: 255, g: 215, b: 0 }
    placement-mode: UNLOCK_REQUIRED   # or ALWAYS_PLACEABLE
    locked-material: null          # null = showcase.locked-slot.material
```

Missing fields get defaults (gold block, unlock required, gold particles), so short hand-written trophies work.

### 5.7 Player data

`playerdata/<uuid>.yml`, one file per player:

```yaml
unlocked: [ trophy-id-1, trophy-id-2 ]
placed:   [ trophy-id-1 ]
```

Every change is written right away in the background; nothing waits for a save on quit or shutdown.

### 5.8 messages.yml

Prefix `&8[&6Trophies&8] &r`. Sections:

- `trophy.*` — unlocked, placed, already placed, locked, not found, gone, need item, no storage, received, dropped (`{name}`)
- `player-not-found` (`{input}`); `player-unknown` comes from bbCore
- `unlock.success`, `unlock.already`, `give.success` (`{name} {player}`)
- `showcase.placed-lore`, `showcase.available-lore` (lines added under trophies in the showcase)
- `admin.*` — every editor prompt and confirmation

### 5.9 Importing from Trophies 2.x

On the first start, if `plugins/Trophies` exists, bbTrophies imports it:

| What | How |
|---|---|
| `trophies.yml` | Copied as is (same format), unless bbTrophies already has one |
| `playerdata/*.yml` | Copied; existing bbTrophies files are never overwritten |
| `showcase.*`, `particles.*` settings | Copied into the new config.yml (your per-slot colours replace the defaults) |
| `messages.*` | Copied into messages.yml **only if you had changed them**; untouched old defaults are skipped so the new texts (with the prefix) stay |
| Trophy items players hold | Still work (old items are recognised) |

The old folder is only read, never changed. The console summarises what was imported. A file `.imported-from-trophies` prevents a second import; delete it and restart to import again. If the old Trophies jar is still installed, the console and online admins are warned to remove it (both plugins use `/trophies`).

### 5.10 Changes compared to Trophies 2.0.1

- Built on bbCore: safer menus, messages in messages.yml, auto-reload, background saving, chat prompts with cancel and timeout.
- Permission nodes renamed to `bbtrophies.*`; `bbtrophies.admin` now includes `viewothers`, `unlock` and `give`.
- Fixed: locked trophies now use the configured locked block; `empty-slot.material` is used for slots without their own colour; trophies can't be dragged or off-hand-swapped into containers, and can be taken out of one; choosing a block for a trophy with a custom head replaces the head; the locked-block picker can reset to the default instead of overwriting the display head; cancelling a chat prompt reopens the menu; `purge` no longer looks up offline names on the main thread.
- Removed: the unused `trophy:` word option, and the cleanup of pre-2.0 `languages` folders.

---

## 6. bbBattlepass

Seasonal battle passes. Players earn XP, go up levels, and at every level claim a **free** reward and, with premium, a **premium** reward. Admins build passes in game (`/battlepass admin`) or in `passes.yml`: items, console commands and any bbCore currency as rewards, optional start and end dates, and premium sold in game for any bbCore price, granted by a permission, or given by a store command.

### 6.1 How it works for players

- `/battlepass` (`/bp`, `/pass`) opens the running pass. When several passes run at once, a picker lists them.
- The menu is a track with one column per level, 7 levels per page:

```
  help  ·  ·  · [you] ·  ·  · season
  PREM  P  P  P  P  P  P  P  PREM     ← premium rewards
   ◀    ▓  ▓  ▒  ░  ░  ░  ░   ▶       ← level bar
  FREE  F  F  F  F  F  F  F  FREE     ← free rewards
  ·  · go to my level · claim all · premium · close
```

- **Level bar:** green = reached, yellow = the level you are working on (progress bar in the lore), grey = locked. The stack size is the level number (up to 64).
- **Rewards** always show the real item, so players see what they are working towards. Their lore says the state: *Unlocks at level N*, *Premium reward*, or **glowing** with *Click to claim!*. Claimed rewards turn into a green *✔ Claimed* pane.
- **Left-click** a glowing reward to claim it; **right-click** any reward to see everything it gives. *Claim all* takes every reward that is ready.
- The menu opens on the first reward waiting to be claimed, or else on the level being worked on. The arrows move 7 levels; shift-click jumps to the first or last page.
- If the inventory is full, items are dropped at the player's feet.
- Players are told when they level up (chat, title, sound) and, on join, when they have rewards waiting.

**XP** comes from playing (50 XP every 5 minutes by default, only while the player moves their camera, so AFK pools earn nothing) and from `/battlepass xp give`, which any quest plugin, event or store can run from the console.

**Premium** counts if *any* of these is true:

1. The player has the pass's premium permission (default `bbbattlepass.premium.<pass id>`, e.g. from a rank).
2. They bought it in the menu (only when the pass has a price; all-or-nothing bbCore payment, with a confirmation screen).
3. An admin or a store ran `/battlepass premium <player> on`.

Premium is retroactive: buying it at level 20 unlocks the premium rewards of levels 1-20.

**Safety:** a claim is saved before anything is given, so double clicks, lag or closing the menu can never give a reward twice. A reward that pays a currency that is currently unavailable (e.g. Vault without an economy plugin) is refused instead of being lost; the console says which currency.

### 6.2 Commands

Main command `/battlepass`, aliases `/bp`, `/pass`. `[pass]` can be left out while exactly one pass is active. Commands that take a player work for **offline players** too, so a store can run them.

| Command | Permission | What it does |
|---|---|---|
| `/battlepass` | `bbbattlepass.use` | Open the running pass (or the picker) |
| `/battlepass open <pass>` | `bbbattlepass.use` | Open a specific pass |
| `/battlepass xp <give\|take\|set> <player> <amount> [pass]` | `bbbattlepass.xp` | Change XP (console OK). The player is told about new levels |
| `/battlepass premium <player> <on\|off> [pass]` | `bbbattlepass.give-premium` | Give or remove premium (console OK; doesn't touch permission-based premium) |
| `/battlepass reset <player> [pass]` | `bbbattlepass.reset` | XP and claimed rewards back to zero; premium is kept |
| `/battlepass check <player> [pass]` (`info`) | `bbbattlepass.check` | Level, XP, premium and claims of a player |
| `/battlepass admin` (`editor`) | `bbbattlepass.admin` | Open the editor |
| `/battlepass reload` (`rl`) | `bbbattlepass.admin` | Reload config.yml, gui.yml, messages.yml and passes.yml |

Example store (Tebex) commands: `bp premium {username} on season-1`, `bp xp give {username} 5000 season-1`.

### 6.3 Permissions

| Permission | Default | Meaning |
|---|---|---|
| `bbbattlepass.use` | everyone | Open passes and claim rewards |
| `bbbattlepass.earn.playtime` | everyone | Earn playtime XP |
| `bbbattlepass.premium.<pass id>` | nobody | Premium in that pass (each pass can use another permission, see `passes.yml`) |
| `bbbattlepass.xp` | op | `/battlepass xp` |
| `bbbattlepass.give-premium` | op | `/battlepass premium` |
| `bbbattlepass.reset` | op | `/battlepass reset` |
| `bbbattlepass.check` | op | `/battlepass check` |
| `bbbattlepass.admin` | op | Editor and reload; includes `xp`, `give-premium`, `reset` and `check` |

Operators have every premium permission, so **ops are premium in every pass** ([2.9](#29-operators-and-permissions)). Test the free track with a non-op account.

### 6.4 The editor (`/battlepass admin`)

| Menu | What you can do |
|---|---|
| **Pass list** | Every pass with its status (green = active, clock = not started, grey = ended, red = disabled). Left-click: settings. Right-click: rewards. Emerald: **create** a pass (type an id in chat; new passes start **disabled** so they never go live half-built) |
| **Pass settings** | Name · **Enabled** · Levels (1-1000) · XP for level 1 · Extra XP per level · **Start** and **End** (`2026-12-01` or `2026-12-01 18:00`, `none` removes) · Premium permission (`default` resets) · **Premium price** (bbCore's price editor; no price = premium can't be bought in game) · **Rewards** · Delete (shift-click the TNT) |
| **Rewards** | The same track players see. Click any reward slot to edit it |
| **Reward editor** | Top 3 rows: the items. Put an item on your cursor and click an empty slot, or shift-click it in your inventory: a **copy** is added (your item stays yours, enchantments, names and custom data included). Click an item to remove it. Below: **Icon** (click with an item on your cursor; right-click for automatic) · **Name** · **Console commands** (add in chat, right-click removes the last one) · **Currencies** (bbCore's price editor, used as "amount to give") · **Clear** (shift-click) |

Every change is saved immediately.

### 6.5 config.yml

```yaml
auto-reload: true
timezone: ""                 # zone of the dates in passes.yml, e.g. Europe/Rome; "" = the server's
claims-after-end: true       # after a pass ends, players can still claim what they reached (no more XP)

playtime-xp:
  enabled: true
  amount: 50                 # XP for every active pass...
  every-minutes: 5           # ...per this many minutes played
  require-movement: true     # only minutes in which the player moved the camera count

level-up:
  sound: "entity.player.levelup"   # "key volume pitch" (volume and pitch optional), "" for none
  title: true

join-reminder: true          # "you have N rewards to claim" on join
```

### 6.6 passes.yml

Written by the editor; you can also edit it by hand (it auto-reloads). Not auto-updated, so deleted passes and rewards stay deleted.

```yaml
passes:
  season-1:                      # id: a-z, 0-9, - and _
    name: "&6&lSeason 1"
    enabled: true
    start: "2026-12-01"          # optional; "2026-12-01 18:00" for a time
    end: "2027-02-01"            # optional
    levels: 30
    xp:
      per-level: 1000            # XP for level 1
      increase-per-level: 0      # each next level needs this much more (0 = flat)
    premium:
      permission: ""             # "" = bbbattlepass.premium.season-1
      price:                     # any bbCore price; [] = can't be bought in game
        - currency: vault
          amount: 50000
    rewards:
      '1':
        free:
          items: ["BREAD 16"]
        premium:
          items: ["IRON_INGOT 16", "COOKED_BEEF 32"]
      '10':
        premium:
          name: "&dMilestone crate"        # optional, shown in the menu
          icon: ENDER_CHEST                # optional, default: the first item
          items: ["DIAMOND 16"]            # "MATERIAL amount", or full items saved by the editor
          commands:                        # run from the console
            - "crate give {player} rare 1" # {player} {uuid} {level} {pass}
          currencies:                      # any bbCore currency
            - currency: vault
              amount: 1000
```

Levels without a reward show a grey *No reward* pane. Lowering `levels` hides the rewards above it without deleting them. Players start at level 0; level *n* needs `per-level + (n - 1) × increase-per-level` XP. Progress is stored as total XP, so changing the curve moves players to the matching level without losing anything.

A pass is **active** while it is enabled and between its start and end. After the end it stays visible for claiming if `claims-after-end` is on; premium can only be bought while it is active.

### 6.7 gui.yml

Titles, materials, names and lore of every player menu button, with placeholders: `{player} {pass} {level} {max_level} {xp} {xp_needed} {percent} {bar} {premium} {claimable} {status} {time_left} {end} {costs}`. On level and reward buttons `{level}` is that column's level. The progress bar look (`progress-bar`), the lines added under rewards per state (`track-menu.reward-lore`) and the status words are configurable too. The track layout itself (rows 2-4) is fixed; the other buttons have a `slot`.

### 6.8 Player data and messages.yml

`playerdata/<uuid>.yml`, one file per player, written in the background after every change:

```yaml
passes:
  season-1:
    xp: 12500
    premium: true
    claimed-free: [1, 2, 3]
    claimed-premium: [1, 2]
```

`messages.yml` (prefix `&8[&6Battle Pass&8] &r`): `pass.*` (not found, not open), `level-up.*` (chat, title, subtitle, rewards ready), `join-reminder`, `claim.*`, `premium.*` (including the confirmation screen), `xp.*` (`xp.playtime` is sent on every playtime payout; set it to `""` to silence it), `reset.done`, `check.result`, `admin.*`.

---

## 7. bbCasino

Casino games played in **animated menus**: reels that spin and stop one by one, a roulette wheel that slows down under the pointer, cards dealt face down and turned over, a light running around a wheel of fortune, a Plinko ball bouncing down the pegs, a rocket climbing until it explodes, and a coin turning between two players' heads. Bets use any bbCore currency (Vault money by default), with limits per game, and the house edge of every game can be checked with `/casino rtp`. The wheel of fortune and crash can also be played **live**: one round for the whole server, where everyone sees the same spin or rocket and every player's bet.

| Game | How it plays | Pays back on average (defaults) |
|---|---|---|
| **Blackjack** | Against the dealer. Hit, stand, double, split (one split), optional surrender. 6 decks in each player's own shoe, blackjack pays 3:2, dealer stands on soft 17 and peeks for blackjack | ~99.5% with perfect strategy |
| **Roulette** | European (one 0) or American (0 and 00). Red/black, odd/even, 1-18/19-36, dozens, columns and single numbers, several bets at once | 97.3% (European) |
| **Slot machines** | Any number of machines in `slots.yml`: 3 or 5 reels, your own paylines, wild and scatter symbols, optional progressive jackpot. Three ship by default (below) | 94.5–96.2% |
| **Baccarat** | Punto Banco with the standard drawing rules. Bet on Player (1:1), Banker (0.95:1) or Tie (8:1) | 98.9% banker, 98.8% player, 85.6% tie |
| **Crash** | The multiplier climbs, faster and faster, until the rocket explodes; cash out in time (or set an auto cash-out). Solo or live | 97% |
| **Wheel of Fortune** | 26 cells around the menu, each with the same chance; you win your bet times the cell. Solo or live | 96.2% |
| **Plinko** | 9 bins, three risk levels (low / medium / high), edges pay the most | 96.3–96.7% |
| **Coinflip** | Player against player: put up a bet, another player matches it, the coin decides. The winner gets both bets minus the house tax | 95% (5% tax) |

The three default slot machines:

| Machine | Reels / lines | Special | Pays back |
|---|---|---|---|
| **Fruit Frenzy** (`fruits`) | 3 reels, 5 lines | Two cherries already pay | 94.9% |
| **Gem Mine** (`gems`) | 5 reels, 9 lines | Pickaxe is wild, Nether Stars pay anywhere | 96.2% |
| **Lucky Sevens** (`sevens`) | 3 reels, 1 line | Three Lucky 7s win the progressive jackpot (2% of every bet goes into it) | 92.5% + 2% jackpot |

### 7.1 How it works for players

- `/casino` opens the lobby: every game, the player's totals (games, wins, total bet, profit, biggest payout) and the leaderboard. `/casino <game>` opens a game directly, e.g. `/casino blackjack`, `/casino slots gems`.
- Every game has the same **bet bar** at the bottom: chips (left-click adds, right-click removes, shift = ten chips), the bet with the balance and limits (click to type an amount such as `2.5k`, right-click for the minimum, shift-click for the maximum), a back button, and the game's button (SPIN, DEAL, LAUNCH, DROP...). The last bet is remembered per game until the restart.
- **Roulette** is different: the chips *select* a value, then each click on the table puts one chip on that bet (right-click takes it back, shift-right-click clears the bet). Single numbers are on their own screen. Chips stay on the table, so SPIN again plays the same bets; *Clear* takes them back.
- **Blackjack**: the totals are on the stacks, so nobody has to hover: the green dye on top shows the hand being played, the pane left of each hand that hand's total, the dealer's skull what the dealer shows. Jacks, queens and kings show as 10 cards. A doubled hand gets a yellow pane. **Your cards land face down**: click each one to turn it over (they glow until you do). The game waits until they are all face up before your next move and before the dealer plays. When the dealer's last card decides the round, it lands face down and turns over after a few beats. The **shoe** (top right) is the box the dealer draws from: each player has their own, 6 decks shuffled together, and it shows how many cards are left (its stack = decks left). It carries over between rounds and a new shoe comes at the cut card (75% dealt) or when the player raises their bet (see [7.4](#74-money-safety)).
- **Baccarat**: click *Bet on PLAYER / TIE / BANKER* to bet and deal; *Deal again* repeats the last bet. The cards land face down and are turned over hand by hand, Player first. **The hand you bet on is yours to turn**: its cards glow and wait for your clicks (a tie bet: both hands). The dealer turns the other hand.
- **Wheel of Fortune** has two screens: the wheel (result, last results, what it pays, SPIN) and the bet screen (chips, amount), opened by clicking the bet. SPIN on the bet screen goes back to the wheel and spins.
- **Crash**: the multiplier grows faster the higher it gets (by default 2x after ~9 s, 10x after ~22 s, 100x after ~34 s). Closing the menu mid-flight cashes out at the current multiplier. The auto cash-out button takes a multiplier typed in chat.
- **Coinflip**: `/casino coinflip` lists open coinflips (click one to accept, click your own to cancel), *Create* opens a bet bar, `/casino coinflip <amount>` creates one directly. Up to 3 open per player; they are refunded when they expire (30 minutes), when the creator logs out, and on restart.
- **Every win lights the menu up**: its background (the frame, the felt, the sky) flashes yellow and green. A big win flashes longer, in rainbow colours.
- Big wins (10x the bet or more by default) and jackpots are announced to the whole server.

**Live wheel and crash.** A live table is one round for the whole server: everyone who opens the game watches the same spin or rocket, and a head for every player shows their bet and, at the end, what they won (crash: who cashed out at what multiplier, and who was still in when it exploded). A round opens with a countdown (20 s wheel, 10 s crash) during which anyone can bet or add to their bet; then bets close and the round plays out. Closing the menu changes nothing: the bet stays in and the result comes in chat. At live crash every player cashes out on their own (button or auto cash-out); logging out mid-flight cashes out at the current multiplier.

There are two ways to run live rounds:
- **Live mode** (`live.enabled: true` under the game in config.yml): the game is always the shared table. The first bet starts the countdown.
- **Events**: an admin runs `/casino live wheel start [seconds]` (or `crash`). Everyone gets an announcement, and while that round runs, opening the game joins it. Afterwards the game is solo again. This works whether or not the game is in live mode.

**Closing a menu never costs anything.** The result of a round is drawn when it starts; the animation only shows it. Close the menu mid-spin and the round finishes at once and pays, and the result is sent in chat. Cards still waiting to be turned over are turned at once. A blackjack hand waiting for a decision is kept instead: `/casino` brings the player back to it, and after 60 seconds without a decision (or on logout) the hand stands by itself.

**One round at a time.** A player can't start a game while a round is running in another one.

### 7.2 Commands

Main command `/casino`, aliases `/cas`, `/gamble`.

| Command | Permission | What it does |
|---|---|---|
| `/casino` | `bbcasino.use` | Lobby (or back to the round left running) |
| `/casino blackjack\|roulette\|baccarat\|crash\|wheel\|plinko` | `bbcasino.use` + `bbcasino.play.<game>` | Open a game |
| `/casino slots [machine]` | `bbcasino.use` + `bbcasino.play.slots` | Machine list, or one machine |
| `/casino coinflip [amount]` (`cf`) | `bbcasino.use` + `bbcasino.play.coinflip` | Open coinflips, or create one |
| `/casino live <wheel\|crash>` | `bbcasino.use` + `bbcasino.play.<game>` | Join the live round (when there is one) |
| `/casino live <wheel\|crash> start [seconds]` | `bbcasino.live.start` | Open a live round for everyone now, announced to the server (default 30 s to bet) |
| `/casino live <wheel\|crash> cancel` | `bbcasino.live.start` | Cancel a live round that hasn't started and refund every bet |
| `/casino stats [player]` | `bbcasino.use` (`bbcasino.stats.others` for others) | Stats per game (console OK with a player) |
| `/casino top [profit\|wagered\|biggest]` | `bbcasino.use` | Top 10 in the `leaderboard-currency` |
| `/casino jackpot [machine]` | `bbcasino.use` | Current jackpots |
| `/casino jackpot <machine> <amount>` | `bbcasino.admin` | Set a jackpot pool (events, compensation) |
| `/casino rtp` (`odds`) | `bbcasino.admin` | Theoretical return of every game, board and machine, from the current config |
| `/casino house` | `bbcasino.admin` | What every game actually took and paid back so far |
| `/casino link <game\|slots:machine>` | `bbcasino.admin` | The block you look at opens that game when right-clicked |
| `/casino unlink` | `bbcasino.admin` | Remove the link from the block you look at (breaking the block removes it too) |
| `/casino reload` (`rl`) | `bbcasino.admin` | Reload config.yml, slots.yml, gui.yml, messages.yml, links.yml |

**Building a casino floor:** put a block (a jukebox, a lectern, a dispenser...) where a machine should be, look at it and run `/casino link slots:sevens`. Right-clicking it opens Lucky Sevens; the block itself can't be used any more.

### 7.3 Permissions

| Permission | Default | Meaning |
|---|---|---|
| `bbcasino.use` | everyone | Lobby, stats, leaderboard, jackpots, linked blocks |
| `bbcasino.play.<game>` | everyone | Play a game (`blackjack`, `roulette`, `slots`, `baccarat`, `crash`, `wheel`, `plinko`, `coinflip`). `bbcasino.play.*` = all |
| `bbcasino.stats.others` | op | `/casino stats <player>` |
| `bbcasino.live.start` | op | Start and cancel live rounds |
| `bbcasino.admin` | op | rtp, house, jackpot set, link, unlink, reload; includes `stats.others` and `live.start` |

A slot machine can also require its own permission (`permission:` in `slots.yml`), e.g. a VIP-only machine.

### 7.4 Money safety

- **Fair draws.** Outcomes use `SecureRandom`. Baccarat deals from a freshly shuffled shoe every round. Blackjack keeps one shoe per player between rounds (so "cards left" means something), reshuffled at the cut card (`cut-card`, 75% dealt) and whenever the player raises their bet (`reshuffle-on-raise`). That second rule is what keeps **card counting** from paying: a counter has to bet more when the cards left are good, and a higher bet gets a fresh shoe. Turning it off lets skilled players beat the house. The shoe is dropped when the player logs out.
- **Live rounds.** Every live bet is taken and written to the ledger like any other. Bets waiting for the countdown are refunded if an admin cancels the round, if their player logs out before it starts, and on shutdown. A round already playing when the server stops jumps to its end and pays (crash: everyone still in cashes out at the current multiplier).
- **Paid exactly once.** A round is settled by the last step of its animation, which runs exactly once whether the player watches, closes the menu, logs out, or the server stops (`/stop` pays every running round first).
- **Crash-safe ledger.** Every bet is written to `ledger.yml` as soon as it is taken and removed when the round is settled. Bets still there at startup belong to rounds a crash interrupted: they are **refunded** when the player next joins (and logged in the console).
- **Never paid twice.** The bet is closed in the ledger before the payout is deposited. A payout that can't be made right now (player offline, currency unavailable) is recorded as owed and paid on the next join.
- **Limits** are checked on every bet (roulette: all bets on the table together). Doubling and splitting at blackjack take the extra bet like at a real table, even above the maximum.
- Whole-number currencies (XP levels, items, PlayerPoints) pay rounded **down**; money pays to the cent.

### 7.5 config.yml

```yaml
auto-reload: true
defaults:                    # every game, unless the game's own section says otherwise
  currency: vault            # any bbCore currency
  min-bet: 10
  max-bet: 100000
  chips: [10, 100, 1000, 10000, 50000]    # up to 5
decision-timeout-seconds: 60 # blackjack hand left waiting -> stand
broadcast: {enabled: true, min-multiplier: 10, min-amount: 0}
leaderboard-currency: vault

games:
  blackjack: {decks: 6, blackjack-pays: 1.5, dealer-hits-soft-17: false, dealer-peeks: true,
              double: true, double-after-split: true, split: true, split-aces-one-card: true, surrender: false,
              cut-card: 0.75, reshuffle-on-raise: true}
  roulette: {type: european}               # or american
  slots: {}                                # machines are in slots.yml
  baccarat: {decks: 8, banker-pays: 0.95, tie-pays: 8, tie-pushes: true}
  crash:
    house-edge: 0.03
    max-multiplier: 100
    speed: 0.05                            # growth per second at take-off
    acceleration: 0.005                    # how much faster it gets every second (0 = steady)
    live: {enabled: false, betting-seconds: 10, result-seconds: 4, announce: false, event-seconds: 30}
  wheel:
    segments:                              # what each kind of cell pays and looks like
      lose: {multiplier: 0, material: GRAY_CONCRETE, name: "&7Lose"}
      x2: {multiplier: 2, material: LIGHT_BLUE_CONCRETE, name: "&b2x"}
    layout: [lose, x2, ...]                # the 26 cells, clockwise from the top-left corner
    live: {enabled: false, betting-seconds: 20, result-seconds: 5, announce: false, event-seconds: 30}
  plinko:
    boards:
      low: {name: "&aLow risk", multipliers: [9 numbers], weights: [9 numbers]}
  coinflip: {tax: 0.05, max-open-per-player: 3, expire-minutes: 30, announce-min: 10000}

sounds:                      # "key volume pitch", "" = silent
  win: "entity.player.levelup 0.8 1.4"
```

`live` (wheel and crash): `enabled` makes the game always live; `betting-seconds` is the countdown after the first bet; `result-seconds` how long the result stays up; `announce` tells the server whenever a live-mode round opens (rounds an admin starts are always announced); `event-seconds` is the countdown of `/casino live <game> start` without a time.

Every game section accepts `enabled`, `currency`, `min-bet`, `max-bet` and `chips`. For example, crash paid in PlayerPoints with its own limits: `crash: {currency: playerpoints, min-bet: 1, max-bet: 500, chips: [1, 10, 50, 100]}`.

**Tuning the odds.** The wheel's odds are how many of the 26 cells each segment has. Plinko weights are relative (`[1, 8, 28, 56, 70, 56, 28, 8, 1]` is the classic bell curve). After any change, `/casino rtp` shows the new return; keep it below 100% or the server prints money.

### 7.6 slots.yml

```yaml
machines:
  fruits:                       # id: a-z, 0-9, - and _
    name: "&c&lFruit Frenzy"
    icon: SWEET_BERRIES
    description: ["&7The classic: 3 reels, 5 lines."]
    permission: ""              # "" = anyone with bbcasino.play.slots
    # currency / min-bet / max-bet / chips / enabled: optional, override the slots settings
    reels: 3                    # 3 or 5; there are always 3 rows
    lines:                      # one row per reel: 0 top, 1 middle, 2 bottom
      - [1, 1, 1]
      - [0, 1, 2]
    symbols:
      cherry:
        material: SWEET_BERRIES # or head-<base64>
        name: "&cCherry"
        weight: 24              # or one per reel: [24, 24, 20]
        pays: {2: 0.25, 3: 2}   # matching from the LEFT on a line -> times the TOTAL bet
      pickaxe: {material: DIAMOND_PICKAXE, name: "&bWild", weight: 4, wild: true, pays: {3: 6}}
      star: {material: NETHER_STAR, name: "&eScatter", weight: 4, scatter: true, pays: {3: 1.5}}
    jackpot:                    # optional
      symbol: seven
      count: 3                  # a line of at least this many also wins the pool
      seed: 10000               # the pool starts (and restarts) here
      contribution: 0.02        # share of every bet added to the pool
```

- Each visible cell is drawn on its own from its reel's weights; payouts are multiples of the **total** bet, so the pay table in the menu reads exactly as it pays.
- A count without its own entry uses the closest lower one: `{1: 2}` on a cherry means "one or more cherries from the left".
- The **wild** stands in for every symbol except the scatter, and pays its own line when that's worth more. The **scatter** pays by how many are anywhere on screen. At most one of each per machine.
- Broken machines are skipped with the reason in the console. The file is never auto-updated, so deleted machines stay deleted.

### 7.7 gui.yml, messages.yml and data files

`gui.yml` holds menu titles, the lobby buttons (slot, material, name, lore), the bet bar, the playing cards (material per suit, colours, and `custom-model-data-start` so a resource pack can give every card its own texture), and the materials of every board (felt, sky, rocket, wheel light, pegs, ball, lamps). Blackjack also has `hand-colors` (the pane next to each hand: active, waiting, doubled, win, push, lose), `suspense-beats` (0 turns the dealer's slow last card off) and the shoe's texts; blackjack and baccarat have `click-to-reveal` (`false`: the player's cards land face up, and at baccarat the dealer turns every card), and `cards.turn-lore` is the hint on a card waiting for a click; the wheel's bet screen has `bet-title`; the live tables have their own sections (`live-wheel`, `live-crash`); `win-flash` sets the flash of a win (colours, big-win colours, how many flashes and how fast, or `enabled: false`). Every key has a built-in default, so you can delete what you don't change.

`messages.yml` (prefix `&8[&6Casino&8] &r`): game names (`games.*`), bet errors (`bet.*`), round results (`result.*`; `lose`, `partial` and `push` are only sent when the player closed the menu before the end), broadcasts, coinflip, live rounds (`live.*`, including the event announcement), stats, top, rtp, house and link messages.

Data files, all written in the background:

| File | Holds |
|---|---|
| `stats.db` | SQLite: plays, wins, total bet, total paid and biggest payout per player, game (each slot machine separately) and currency |
| `ledger.yml` | Bets in play and money owed to players (see [7.4](#74-money-safety)). Don't edit it while the server runs |
| `jackpots.yml` | Jackpot pool of each machine (saved every 5 seconds and on shutdown) |
| `links.yml` | Blocks that open a game |

---

## 8. bbStocks

A **stock market** for the server: players buy shares of made-up companies whose prices move at random every few seconds, and follow them on **charts drawn in the menus**. News move a price at once, and the biggest ones are announced to everyone. Prices use any bbCore currency (Vault money by default). Every trade pays a small fee and nobody can predict the next move, so the market can't be farmed for money.

Ten companies ship by default:

| Ticker | Company | First price | A typical day moves |
|---|---|---|---|
| `DIAM` | Diamond Mining Co. | 120 | 2.5% |
| `BOOM` | Creeper Demolition Ltd. | 45 | 6% |
| `ENDR` | Ender Logistics | 80 | 3.5% |
| `VLGR` | Villager Trading Corp. | 60 | 1.5% |
| `NRG` | Nether Energy | 95 | 4% |
| `RDST` | Redstone Technologies | 150 | 3% |
| `FLY` | Elytra Airlines | 210 | 3% |
| `CAKE` | Cake & Co. | 25 | 2% |
| `SLME` | Slime Bounce Inc. | 12 | 8% |
| `NTHR` | Netherite Holdings | 500 | 1.2% |

### 8.1 How it works for players

- `/stocks` opens the market: every company with its price, its change over the last 24 hours and 7 days, a **small chart of the last day** in its tooltip, and how much of it you own (companies you own glow). Click one to open its chart.
- **The chart** fills the top five rows of the menu: nine columns, one per period, oldest on the left and now on the right. Each column is filled up to the price its period closed at. The chart is green when the price is higher than where the chart starts, red when lower, and grey over periods when the server was off. Hover a column for its close (and change), high, low and open; each row also says which price it stands for. The clock button changes the length (1 hour, 6 hours, 1 day, 1 week, 1 month, 1 year), the arrows scroll back in time, and the newest column glows and moves with every price change.
- **BUY / SELL** open a screen to choose how many: ±1, ±10, ±100 (shift-click for ten times as many), type a number, *as many as I can* or *all*. The confirm button shows what you pay or get, the fee, and for a sale the profit on those shares. The price can still move before you click: the trade happens at the price of that moment. `/stocks buy DIAM 10` and `/stocks sell DIAM all` do the same from chat.
- **Your portfolio** (`/stocks portfolio`) shows what your shares are worth, what you paid, the profit if you sold now, the profit already made by sales, the fees paid and the number of trades, then every company you own with its profit and chart.
- **News**: now and then something happens to a company and its price jumps up or down (3–8% by default). A company's menu lists its last five headlines. Those moving a price 5% or more are announced in chat, e.g. *NEWS Creepers blow up a Diamond Mining Co. warehouse » DIAM ▼ -6.40%*.
- Prices move every 20 seconds, whether anyone is online or not. While the server is off they keep moving too: the missed time is played through at start-up (up to 7 days). A company listed for the first time comes with 7 days of past prices, so its charts aren't empty.

### 8.2 Commands

Main command `/stocks`, aliases `/stock`, `/stockmarket`, `/exchange`.

| Command | Permission | What it does |
|---|---|---|
| `/stocks` | `bbstocks.use` | Open the market |
| `/stocks list` | `bbstocks.use` | Every price and its change over 24 hours, in chat |
| `/stocks view <ticker>` | `bbstocks.use` | Open a company's chart (aliases `chart`, `info`) |
| `/stocks buy <ticker> <shares\|max>` | `bbstocks.trade` | Buy shares |
| `/stocks sell <ticker> <shares\|all>` | `bbstocks.trade` | Sell shares |
| `/stocks portfolio` | `bbstocks.use` | Open your portfolio |
| `/stocks portfolio <player>` | `bbstocks.portfolio.others` | A player's shares, in chat (works for offline players) |
| `/stocks setprice <ticker> <price>` | `bbstocks.admin` | Set a price |
| `/stocks news <ticker> <percent> [headline]` | `bbstocks.admin` | Move a price now, with a news everyone sees: `/stocks news BOOM -20 A creeper got into the office`. Without a headline, a random one fitting the move |
| `/stocks pause` / `/stocks resume` | `bbstocks.admin` | Freeze prices and close trading / open the market again |
| `/stocks reload` | `bbstocks.admin` | Reload config.yml, stocks.yml, gui.yml and messages.yml |

### 8.3 Permissions

| Permission | Default | Allows |
|---|---|---|
| `bbstocks.use` | everyone | The market, charts, your portfolio, `/stocks list` |
| `bbstocks.trade` | everyone | Buying and selling |
| `bbstocks.portfolio.others` | op | `/stocks portfolio <player>` |
| `bbstocks.admin` | op | `setprice`, `news`, `pause`, `resume`, `reload`, messages about automatic reloads. Includes `bbstocks.portfolio.others` |

### 8.4 How prices move

- Every move is a random step drawn at the moment it happens, from a secure random source, and it doesn't depend on any earlier move. A company's `volatility` sets how big a typical day's move is. Changing `tick-seconds` doesn't change that: more ticks just means smaller, more frequent moves.
- With `drift: 0` (the default) the **average** price never changes, and a news is as likely to push a price up as down, by the same amount. So no way of trading wins on average: some players gain, some lose, and the 1% fee on every trade takes a little money out of the economy, like a casino's house edge. What players buy or sell doesn't move prices, so nobody can pump a stock either.
- Randomness has one side effect: most prices slowly sink over the months while a few climb a lot, and the average stays put. With the default news, a company moving 3% a day typically ends a year about 30% lower; a calm one (1.2%) about 18% lower; a wild one (8%) about 75% lower. A positive `drift` makes a company tend to rise instead, which means that holding it creates money.
- **Trades can't create money or shares.** A buy takes the money, then adds the shares. A sale removes the shares, then pays, and gives the shares back if the payment fails. A buy is rounded up and a sale down to what the currency can move (cents, or whole units). A player can own at most `max-shares` (10,000) of each company. Every trade is saved at once.

### 8.5 config.yml

```yaml
auto-reload: true
currency: vault                 # any bbCore currency
market:
  tick-seconds: 20              # seconds between two price moves
  offline-days: 7               # time the server was off that is played through at start-up (0 = prices wait)
  listing-history-days: 7       # made-up past for a newly listed company (0 = its chart starts empty)
trading:
  fee-percent: 1.0              # on every buy and sale; the money leaves the economy
  max-shares: 10000             # per player and company
news:
  per-day: 0.3                  # per company, on average
  min-move: 0.03                # a news moves the price by 3%...
  max-move: 0.08                # ...to 8%, up or down
  broadcast-above: 0.05         # announce news of 5% or more (-1 = never)
  good: ["{company} reports record profits", ...]     # {company}, {ticker}
  bad: ["Creepers blow up a {company} warehouse", ...]
chart:
  timeframes:                   # the chart is 9 columns wide; column = how long each one lasts
    - {name: "1 hour", column: 7m}
    - {name: "1 day", column: 160m}
    - {name: "1 year", column: 41d}   # (six lengths by default)
  default: "1 day"
  time-zone: ""                 # e.g. Europe/Rome; empty = the server's
sounds: {buy: ..., sell: ..., error: ..., click: ..., news-up: ..., news-down: ...}
```

A chart length can be any whole number of minutes per column. Prices are kept per minute for about a day, per hour for about two months and per day for about two years; a chart reaching further back shows empty columns there.

### 8.6 stocks.yml

```yaml
stocks:
  DIAM:                         # the ticker players type: 1-8 letters or digits
    name: "Diamond Mining Co."
    icon: DIAMOND_PICKAXE       # or head-<base64>
    description: ["&7Deep mines, deeper pockets."]
    price: 120                  # first price; after that the market remembers it
    volatility: 2.5             # % a typical day moves: 1-2 calm, 3-5 lively, 8 and up wild
    drift: 0                    # % a year it tends to rise (0 = no trend)
    enabled: true               # false = not traded or shown; players keep their shares
    news-good: [...]            # optional: its own headlines
    news-bad: [...]
```

A company you add is listed on the next reload, with its made-up past. Deleting one takes it off the market: players keep its shares (shown as "not on the market") and can trade them again if it comes back with the same ticker. `stocks.yml` is not auto-updated, so deleted companies stay deleted.

### 8.7 gui.yml, messages.yml and data files

`gui.yml` sets how prices look (`price-format`, e.g. `"${price}"`) and how changes are written (`change.up/down/flat`), the tooltip chart (`mini-chart`: columns, lines, characters and colours), the big chart's materials (`chart`: line, area and background in green, red and grey) and time formats, and the menus' titles and fillers. Every key has a built-in default.

`messages.yml` (prefix `&8[&aStocks&8] &r`): market errors, trades, the news announcements (`news.broadcast-up/down`), `/stocks list`, portfolio and admin messages.

Data files, written by the plugin (edit them only with the server stopped):

| File | Holds |
|---|---|
| `data/market.yml` | Every price, when it last moved and its last news; `paused: true` while the market is paused. Written every tick |
| `data/history/<TICKER>.csv` | Past prices for the charts, per minute, hour and day. Written every 5 minutes and on shutdown |
| `players/<uuid>.yml` | Each player's shares, what they paid for them, and their totals. Written after every trade |

---

## 9. bbPolls

**Polls** for the server. Admins write a question and its options in game and start the poll; everyone online gets a chat announcement they can click to vote. Players vote in a menu where every option has a **coloured bar** showing its share of the votes, and the bars move as votes come in. When the poll ends (on time or by hand) the result is announced, and it stays in `/polls` for a week.

### 9.1 How it works for players

- `/polls` lists the open polls first (the ones waiting for your vote glow), then those that ended in the last 7 days, each with its leading options.
- Click a poll to open it: one row per option, with a bar of 7 cells for its share of the voters, its percentage and votes, and a green marker on your own vote. Click an option to vote, and click another to change your vote (if the poll allows it). In a poll with several choices, each click ticks or unticks an option, up to the limit. In a poll where votes are final, you choose and then confirm. *Take my vote back* withdraws it.
- Depending on the poll, the results show all the time, once you have voted, or only when it ends. Some polls show who voted what (in the tooltips); by default they are anonymous.
- **When you join** with polls you haven't voted in, you get an announcement: a framed list of those polls in chat, soonest to end first, with the time left. Click a poll to vote. A title appears on screen and a chime plays. After that you get a one-line reminder every 30 minutes and 10 minutes before a poll ends. Clicking a reminder opens the poll.
- Some polls give a reward for voting, once per poll.
- `/polls vote <poll> <option>` votes from chat (`/polls vote 3 2` = option 2 of poll #3), and `/polls results <poll>` prints the results.

### 9.2 Making a poll

1. `/polls` → *New poll* (or `/polls create <question>`), and type the question in chat. The editor opens.
2. Add the options with *+ Add an option*. Left-click an option to rename it, right-click it to use the item in your hand as its icon, and shift-right-click to remove it. Without an icon, an option shows a block in its colour.
3. Set the rules: how many options a player picks, whether votes can be changed, when the results show, whether voters are shown, how long it runs (`2d`, `12h`, `1d 6h`, or `none` for "until I end it"), a permission needed to vote, and vote rewards on or off. *Preview* shows the poll as players will see it.
4. *Start the poll*: everyone online gets the announcement.

Once a poll has started, options can't be added or removed and the voting rules are locked, because the votes depend on them. The question, the options' names and icons, the length (which moves the end), when results show, the permission and the rewards can still change. *End the poll now* closes it early and announces the result; *Delete* removes it with its votes. Polls are numbered `#1`, `#2`...; numbers are never reused.

Votes are stored with the player's id, so nobody can vote twice and players can change their vote. "Anonymous" means that nobody sees in game who voted what; the poll's file still says it.

### 9.3 Commands

Main command `/polls`, aliases `/poll`, `/survey`.

| Command | Permission | What it does |
|---|---|---|
| `/polls` | `bbpolls.use` | The list of polls |
| `/polls view <poll>` | `bbpolls.use` | Open a poll |
| `/polls vote <poll> <option> [option...]` | `bbpolls.vote` | Vote from chat |
| `/polls results <poll>` | `bbpolls.use` | The results in chat (when they are shown) |
| `/polls list` | `bbpolls.use` | The open polls in chat (click one to open it) |
| `/polls create <question>` | `bbpolls.admin` | A new poll; opens its editor (from the console: prints its number) |
| `/polls option <poll> add <text>` | `bbpolls.admin` | Add an option to a poll that hasn't started (handy from the console) |
| `/polls edit <poll>` | `bbpolls.admin` | Open a poll's editor |
| `/polls start <poll>` / `end <poll>` | `bbpolls.admin` | Start a poll and announce it / end it now and announce the result |
| `/polls delete <poll>` | `bbpolls.admin` | Delete a poll and its votes |
| `/polls voters <poll>` | `bbpolls.admin` | Who voted what (only for polls that show their voters) |
| `/polls reload` | `bbpolls.admin` | Reload config.yml, gui.yml and messages.yml |

### 9.4 Permissions

| Permission | Default | Allows |
|---|---|---|
| `bbpolls.use` | everyone | Seeing the polls and their results |
| `bbpolls.vote` | everyone | Voting (a poll can ask for one more permission on top) |
| `bbpolls.admin` | op | Making, editing, starting, ending and deleting polls, always seeing the results, drafts, messages about automatic reloads |

### 9.5 config.yml

```yaml
auto-reload: true
default-duration: 1d            # length of a new poll; none = until an admin ends it
max-options: 10
show-ended-days: 7              # ended polls stay in everyone's /polls this long
announce:
  start: true                   # "NEW POLL ... Click here to vote!"
  end: true                     # the result
  ending-soon-minutes: 10       # remind those who haven't voted (0 = no)
remind:
  on-join: true                 # the join announcement: polls to vote in (clickable), a title and a sound
  join-delay-seconds: 3         # after the server's own join messages
  join-title: true
  join-list: 5                  # most polls listed; the rest: "and 3 more in /polls"
  every-minutes: 30             # a one-line reminder; 0 = only on join
rewards:                        # once per poll and player; each poll turns them on or off
  default: false                # for new polls
  currency: vault               # any bbCore currency
  amount: 0
  commands: []                  # console commands: {player}, {uuid}, {poll}
sounds: {vote: ..., start: ..., end: ..., join: ..., click: ..., error: ...}
```

### 9.6 gui.yml, messages.yml and data files

`gui.yml` sets the option colours (the bars and the default icons, in order), how wide questions are wrapped, the status texts, the list's icons for each kind of poll (waiting for your vote, open, ended, draft), the bar's empty and hidden cells, and the menus' titles and fillers. Every key has a built-in default.

`messages.yml` (prefix `&8[&dPolls&8] &r`): the announcements (the start one is several lines), the join announcement (`join.*`, with its title), reminders, vote messages, the editor's chat prompts and the chat results.

Data files, written by the plugin within a second of every change (edit them only with the server stopped):

| File | Holds |
|---|---|
| `data/polls/<number>.yml` | One poll: question, options, rules, times and every vote |
| `data/state.yml` | The number of the next poll |

---

## 10. bbMinions

**Minions that farm for you.** A minion is a small helper that stands in the middle of a 5×5 field and farms one crop on it: wheat, carrots, potatoes, beetroots, melons, pumpkins, sugar cane, cactus, nether wart or sweet berries. It harvests by itself every few seconds and keeps the harvest in its storage. It goes on farming while nobody is near it and while the server is off. Players collect or sell the storage in its menu, and upgrade it to make it faster and hold more.

### 10.1 How it works for players

1. **Get a minion** from `/minions shop` (or from an admin). It is a head item with your face.
2. **Build its field first.** The field is the 24 blocks around the minion at its own height. Each spot needs air, with the right soil one block lower. The minion never makes the soil, and crops follow the vanilla rules, so a field that would work in vanilla works for a minion:

   | Crop | Grows on | Also needs |
   |---|---|---|
   | Wheat, carrots, potatoes, beetroots | farmland only (never dirt) | water within 4 blocks |
   | Melons, pumpkins | a stem on farmland; the fruit on a free spot next to it, on farmland, dirt or grass | water within 4 blocks of the stem's farmland |
   | Sugar cane | sand, red sand, dirt or grass | water right next to that block |
   | Cactus | sand or red sand, on every other spot | nothing right next to it |
   | Nether wart | soul sand | |
   | Sweet berries | grass, dirt, podzol, coarse dirt or farmland | |

   Melons and pumpkins leave room for the fruit: the minion plants rows of stems and leaves the rows between free. On the classic 5×5 field the two rows next to the minion are stems and the outer rows and the minion's own row stay free, so each of its 10 stems has a spot for its melon. If you build your own rows (farmland for the stems, dirt for the fruit) the minion follows them, along either side. Cacti grow like a checkerboard, so no two are side by side.

   The classic build is a water block in the middle with a carpet on it and farmland all around the water:

   ```
   crop  crop  MINION  crop  crop     ← the minion stands on the carpet
   farm  farm  water   farm  farm     ← one block lower: the water keeps the whole 5×5 wet
   ```

   Place the minion on the carpet: it steps onto it, into the carpet's block. On any other block it stands on top of it. Either way, the crops grow at its height and the soil is the layer below.
3. **It checks its field and plants it.** It turns to each spot with the right soil and plants a seedling there, one after another, and tells you how many spots it found. A melon or pumpkin stem grows first, then bends towards the spot beside it, where its fruit grows. Spots you till or make wet later are planted at once. A spot that loses its soil, its water or its air loses its crop.
4. **It harvests**: it turns to a crop (a melon or pumpkin, not its stem) and swings its hoe. The crop breaks and grows back, and the harvest goes into its storage. The hologram above it shows how full it is. Everyone can see it, and players who don't own the minion also see whose it is.
5. **Right-click it** to open its menu:
   - **Storage**: what it holds. Click an item to take a stack, shift-click to take all of it, or use *Collect all*.
   - **Sell all**: sells everything that has a price, and the money goes straight to you.
   - **Item filter** (next to the storage, for minions that harvest more than one item: wheat and seeds, potatoes and poisonous potatoes, beetroots and seeds): what it keeps and what it throws away. Click an item to switch it, shift-click to keep only that one, or use *Keep everything*. Thrown-away items are never stored, so they don't fill its storage; what is already stored stays. It always keeps at least one item. Free unless `filter.price` says otherwise.
   - **Upgrade**: the next tier, with its speed, storage and cost.
   - **Fertilizer**: bone meal makes it 25% faster for 15 minutes, a bone block for 135 minutes. Click to use one from your inventory, or shift-click to use all of them. You can also right-click the minion while holding the fertilizer (sneak to use all).
   - **Upgrades**: a page with three upgrades. Each is bought once per minion and can then be switched on and off for free. The menu says when an upgrade does nothing for that minion's crop, and doesn't sell it.
     - *Auto-sell*: the storage sells by itself every time it fills up, at 90% of the price. You are paid every 5 minutes while you're online and when you join, or you can take the money at once in the menu.
     - *Auto-smelt*: what it harvests comes out of a furnace, so potatoes become baked potatoes and cactus becomes green dye. These are the only crops with a vanilla furnace recipe.
     - *Auto-block*: it packs 9 of an item into its block: wheat into hay bales, melon slices into melons, nether wart into nether wart blocks. 30 wheat then take 6 places in its storage instead of 30, so it fills up much later.

     Switching auto-smelt or auto-block on also processes what is already in the storage. They work together: smelted items are packed too if they have a block.
   - **Field**: how many spots it can farm (for melons and pumpkins, the stems with room for their fruit), what soil it needs, how many spots miss water or room, and its crop's rules.
   - **Pick up**: gives you the minion back as an item. It keeps its tier, its upgrades, its item filter, its fertilizer time and its harvest count, and its storage goes into your inventory.
6. **`/minions`** lists all your minions with where they are and how full they are, and pays out their auto-sell money.

A full minion stops until you empty it, and the time it spends full is lost, unless auto-sell is on. A minion with no usable spot doesn't farm; its hologram says what it needs ("Needs farmland around it", "Its farmland needs water", "Its sugar cane needs water next to it", "Its cactus has no room to grow"). Fewer spots don't make it slower: the field is there for the looks and to make players build one.

Minions keep farming while their chunk is unloaded. What they farmed is added when the chunk loads again (or when the owner opens `/minions`), up to `away.max-hours` (24) at a time. The storage usually fills up long before that.

The crops are display entities, not blocks, so they can't be broken, trampled or washed away, and nothing ever drops from them. The soil under them is real. Farmland in a field never turns back into dirt and can't be trampled. Nothing can be built inside or on top of a minion, and the carpet it stands on can't be broken while it's there. Nobody else can open, rob or pick up your minion; admins can.

### 10.2 Tiers

| Tier | A harvest every | Storage (items) | Upgrade cost |
|---|---|---|---|
| I | 30 s | 128 | (the shop price) |
| II | 27 s | 192 | 2,500 |
| III | 24 s | 256 | 5,000 |
| IV | 21.5 s | 384 | 10,000 |
| V | 19 s | 512 | 20,000 |
| VI | 17 s | 640 | 35,000 |
| VII | 15 s | 768 | 60,000 |
| VIII | 13 s | 1,024 | 100,000 |
| IX | 11.5 s | 1,280 | 160,000 |
| X | 10 s | 1,600 | 250,000 |

Each type multiplies the seconds by its `harvest-time`: 1.3 for melon and pumpkin, 1.2 for nether wart, 1.1 for sugar cane and cactus, 1.0 for the rest. The hoe a minion holds changes with its tier, from wood to netherite. With the default prices a tier I minion makes about 200–290 money an hour; tier X makes three times that.

### 10.3 Commands

Main command `/minions`, alias `/minion`.

| Command | Permission | What it does |
|---|---|---|
| `/minions` | `bbminions.use` | Your minions: where they are, how full, their auto-sell money |
| `/minions shop` | `bbminions.shop` | Buy minions (tier I) |
| `/minions give <player> <type> [tier] [amount]` | `bbminions.admin` | Give minion items, e.g. `/minions give Steve wheat 3` |
| `/minions list <player>` | `bbminions.admin` | A player's minions; click one to teleport to it, shift-right-click to delete it |
| `/minions remove` (`delete`) | `bbminions.admin` | Delete the minion you look at for good: no item back, its storage and unpaid auto-sell money are lost |
| `/minions remove near [radius] [confirm]` | `bbminions.admin` | Every minion within the radius (default 16, at most 128). The first time it only says how many; add `confirm` to delete them |
| `/minions remove player <name> [confirm]` | `bbminions.admin` | Every minion of the player, loaded or not, including ones of a type that was removed (works from the console) |
| `/minions reload` | `bbminions.admin` | Reload config.yml, minions.yml, gui.yml and messages.yml |

Deleting is for admins only. An owner who is online is told that an admin deleted their minions or spawners; set `remove.yours-removed` to `""` in the plugin's `messages.yml` to turn that off.

### 10.4 Permissions

| Permission | Default | Allows |
|---|---|---|
| `bbminions.use` | everyone | Placing, using and picking up your own minions; `/minions` |
| `bbminions.shop` | everyone | Buying in `/minions shop` |
| `bbminions.limit.<n>` | — | Placing up to n minions (the highest wins; without one: `limits.default`, 5) |
| `bbminions.limit.unlimited` | nobody | Placing any number of minions |
| `bbminions.admin` | op | `give`, `list`, `reload`; opening and picking up anyone's minion; no limit |

Minions are placed like blocks, so land-claim and region plugins decide where they can go, as for any block.

### 10.5 config.yml

```yaml
auto-reload: true
limits:
  default: 5                    # raised with bbminions.limit.<n>
disabled-worlds: []
field:
  radius: 2                     # 2 = a 5x5 square (1 to 4)
  show-crops: true              # the growing crops (display entities)
  view-range: 0.6               # how far they are seen (1.0 = about 64 blocks)
  regrow-ticks: 40              # the grow-back animation
  needs-water: true             # crops need water as in vanilla: farmland within 4 blocks, sugar cane right next to it
  protect-farmland: true        # farmland in fields never turns into dirt and can't be trampled
  harvest-particles: true
  harvest-volume: 0.35          # the crop's break sound (0 = silent)
away:
  enabled: true                 # farm while unloaded and while the server is off
  max-hours: 24                 # longest stretch added in one go (0 = no limit)
sell:
  enabled: true                 # Sell all and auto-sell
  currency: vault               # any bbCore currency
  source: both                  # both, essentials or bbminions: where prices come from (see below)
  prices: {WHEAT: 1.5, WHEAT_SEEDS: 0.2, CARROT: 1.2, ...}   # items without a price can't be sold
auto-sell:
  price: [{currency: vault, amount: 15000}]
  rate: 0.9                     # share of the price it pays
  payout-minutes: 5
filter:
  price: []                     # the item filter: [] = free; a price = bought once per minion
auto-smelt:
  price: [{currency: vault, amount: 10000}]
  items:                        # what becomes what (the vanilla furnace recipes); none turns one off
    POTATO: BAKED_POTATO
    CACTUS: GREEN_DYE
auto-block:
  price: [{currency: vault, amount: 10000}]
  items:                        # item: the block 9 of them make ("HAY_BLOCK 4" for another amount); none = off
    WHEAT: HAY_BLOCK
    MELON_SLICE: MELON
    NETHER_WART: NETHER_WART_BLOCK
fertilizer:
  items:
    BONE_MEAL:  {speed: 25, minutes: 15}
    BONE_BLOCK: {speed: 25, minutes: 135}
  max-minutes: 1440             # most fertilizer time a minion holds
storage:
  autosave-seconds: 60
hologram:
  enabled: true
  height: 1.25
sounds: {place: ..., pickup: ..., upgrade: ..., sell: ..., fertilize: ..., click: ..., error: ...}
```

Feeding the same fertilizer adds time. A stronger one replaces a weaker one, and a weaker one is refused while a stronger one is working.

**Prices from EssentialsX's worth.yml.** `sell.source` works like `source` in bbSpawners' `prices.yml` ([Using EssentialsX's worth.yml](#pricesyml)):

| `source` | Price of an item |
|---|---|
| `both` (default) | EssentialsX's `worth.yml` when it lists the item, otherwise `sell.prices` |
| `essentials` | Only `worth.yml`; items it doesn't list can't be sold |
| `bbminions` | Only `sell.prices` |

So with EssentialsX installed, "Sell all" and auto-sell pay what `/sell` pays, and a `/setworth` counts within 5 seconds (open minion menus update). Without EssentialsX, `both` simply uses `sell.prices`. The console says at startup how many prices came from worth.yml.

Everything the upgrades make can be sold. Without its own price, a smelted item sells like the raw one and a block like the 9 items it is made of. With worth.yml that is worth.yml's price of what it is made of, so if worth.yml lists wheat but not hay bales, a hay bale sells for 9 wheat at the worth.yml price and auto-block never changes what a harvest is worth. The recipe lists get new entries with updates; to turn one off, set it to `none` rather than deleting it.

### 10.6 minions.yml

The types and the tiers they share. Edits apply to placed minions too. If you delete a type, its placed minions wait, saved but not shown, until you add it back; the console lists them on startup.

```yaml
types:
  wheat:
    name: "&eWheat Minion"
    crop: WHEAT                  # the block growing in its field (shown fully grown)
    soil: [FARMLAND]             # under each spot, already there (the minion never makes it)
    harvest-time: 1.0            # times the tier's seconds
    drops:                       # one harvest
      - item: WHEAT
        amount: 1
      - item: WHEAT_SEEDS
        amount: 0-2              # a range; add chance: 5% for a rare drop
    color: "#E8C547"             # its leather clothes
    head: owner                  # the owner's skin, a head texture (base64) or an item like CARVED_PUMPKIN
    price: 2500                  # tier I in /minions shop; no price = not in the shop
tiers:
  1: {seconds: 30, storage: 128, tool: WOODEN_HOE}
  2: {seconds: 27, storage: 192, cost: 2500, tool: WOODEN_HOE}
  # ...
```

Prices and costs take every form bbCore knows ([2.5](#25-prices-and-currencies)), e.g. `cost: [{currency: playerpoints, amount: 50}]`. Give every drop a sell price in `config.yml`, or it can't be sold.

`soil` can only narrow what the crop grows on in vanilla (the table in [10.1](#101-how-it-works-for-players)), for example sweet berries only on podzol. Blocks the crop can't grow on are ignored, and the console lists them in one line on startup. This matters for servers that have the `minions.yml` of the first bbMinions build, where wheat, carrots, potatoes and beetroots listed `DIRT` and `GRASS_BLOCK` and had `till: true`: tilling is gone, so those entries are ignored now and can be deleted, along with `till`. Delete the file to get the current one. For a melon or pumpkin minion `soil` is where the stems go, always farmland; their fruit grows on farmland or any dirt. A crop the table doesn't list (bamboo, say) grows on exactly the `soil` you give it.

### 10.7 gui.yml, messages.yml and data

`gui.yml` has the hologram lines, including `hologram.others` (*Owner: Steve*, added for everyone but the owner; `[]` turns it off), the status texts (working, fertilized, full, no field, dry farmland, sugar cane without water, no room), the minion item's name and lore, and every button of the minion menu, `/minions` and the shop. Every key has a built-in default.

`messages.yml` (prefix `&8[&aMinions&8] &r`) has what players are told when they place, pick up, collect, sell, upgrade and fertilize, and about auto-sell payouts.

`data/minions.db` (SQLite) holds every placed minion: owner, type, tier, place, storage, fertilizer, auto-sell, unpaid money and harvest count. Changes are written every `storage.autosave-seconds` and on shutdown. Don't edit it while the server runs.

---

## 11. For developers

### 11.1 Building

```bash
mvn clean package      # from the repository root: builds every module and runs the unit tests
```

Every jar ends up in one folder, `jars/` at the root of the repository, ready to copy into the server's `plugins/`:

```
jars/
├── bbBattlepass-1.0.0.jar   bbCasino-1.0.0.jar   bbCore-1.0.0.jar      bbMinions-1.0.0.jar
└── bbPolls-1.0.0.jar        bbSpawners-1.0.0.jar bbStocks-1.0.0.jar    bbTrophies-3.0.0.jar
```

`mvn clean` from the root empties `jars/` first, so it only ever holds the jars of the last build. Building one module (`mvn package -pl bamboo-minions`) replaces just its jar. bbCore's jar there is the shaded one (bStats inside); `bamboo-core/target/original-bbCore-1.0.0.jar` is the unshaded leftover. The folder is set in the root `pom.xml` (`maven-jar-plugin` `outputDirectory`).

Java 21, Spigot API 1.20.6. `mvn install` once to use `it.bamboo:bamboo-core:1.0.0` from another project (scope `provided`: bbCore is a plugin at runtime, never shade it).

### 11.2 Repository layout

```
pom.xml                    parent: Java 21, dependency versions, modules
bamboo-core/               it.bamboo.core       bbCore
bamboo-spawners/           it.bamboo.spawners   bbSpawners
bamboo-trophies/           it.bamboo.trophies   bbTrophies (own version, 3.0.0)
bamboo-battlepass/         it.bamboo.battlepass bbBattlepass
bamboo-casino/             it.bamboo.casino     bbCasino
bamboo-stocks/             it.bamboo.stocks     bbStocks
bamboo-polls/              it.bamboo.polls      bbPolls
bamboo-minions/            it.bamboo.minions    bbMinions
system_architecture.md     design rules: read before changing the plugins
implementation_plan.md     original design and exploit checklist
docs/                      diagrams
```

Each module: `src/main/java`, `src/main/resources` (plugin.yml with `${project.version}`, default configs), `src/test/java` (JUnit 5, runs without a server).

### 11.3 Writing a new Bamboo plugin

```java
public final class MyPlugin extends BambooPlugin {

    @Override protected int requiredCoreApi() { return 4; }       // refuse to start on an older bbCore
    @Override protected int bStatsId() { return 12345; }          // 0 = no metrics
    @Override protected int spigotResourceId() { return 0; }      // >0 = update check
    @Override protected String[] configIgnoredPrefixes() { return new String[0]; }  // map sections admins edit
    @Override protected String adminPermission() { return "myplugin.admin"; }      // told about auto-reloads
    @Override protected String startupSummary() { return widgets.size() + " widgets"; }  // in the startup message

    @Override
    protected void onBambooEnable() {          // config.yml, messages.yml and gui.yml are already loaded
        new MyCommand(this).register();
        getServer().getPluginManager().registerEvents(new MyListener(this), this);
        setAutoReload(getConfig().getBoolean("auto-reload", true));
    }

    @Override
    protected void onReload() {                // reloadAll() already reloaded config, messages and gui.yml
        setAutoReload(getConfig().getBoolean("auto-reload", true));
    }

    @Override
    protected void onBambooDisable() { }       // still runs before bbCore shuts down
}
```

`plugin.yml` needs `depend: [bbCore]`. The plugin's files are in `plugins/bbPlugins/<name>/`: `getDataFolder()`, `getConfig()` and `saveResource()` already point there. To find another plugin's folder (e.g. Essentials), use `PluginFolders.serverPluginsFolder(plugin)`, never `getDataFolder().getParentFile()`. `BambooPlugin` handles the bbCore version check, `config.yml` creation and auto-update, `messages.yml` (falls back to bbCore's), `gui.yml`, bStats, the update check, safe enabling (an exception disables the plugin cleanly), reloading (`reloadAll()`, and automatically on file edits with `setAutoReload`) and closing the plugin's menus on disable. Inside: `messages()`, `gui()`, `tasks()`, `core()`, `reloadAll()`, `notifyAdmins(key, ...)`, `saveConfigAsync()`. `startupSummary()` is the few words next to the plugin's name in bbCore's startup message. Numbers in it are highlighted, and it is called once, after every plugin is enabled. Overriding it doesn't need `requiredCoreApi()` 6: an older bbCore just never calls it. For the command, `new ReloadCommand(this, permission, description)` is the standard `/myplugin reload`.

### 11.4 bbCore API tour

| Package | Main classes | Use |
|---|---|---|
| `plugin` | `BambooPlugin`, `ModuleRegistry`, `PluginFolders`, `StartupMessage` | Base class; list of loaded Bamboo plugins; the shared `plugins/bbPlugins/` folder (`serverPluginsFolder(plugin)` for other plugins' folders); the console summary at startup |
| `gui` | `BambooGui<P>`, `PaginatedGui<P, T>`, `ConfirmGui`, `GuiButton`, `ItemTemplate`, `GuiConfig` | Menus. `build()` fills the inventory; `refresh()` rebuilds in place; `navigate(() -> new Other(...))` switches menus safely; `abort(msg)` cancels opening. Helpers: `addBackButton(slot, () -> new Previous(...))`, `addCloseButton(slot)`, `fillEmpty(material)`, `ask(messageKey, onInput, onCancel, placeholders...)` (closes the menu and asks in chat). Hooks: `onTopClick`, `allowPlayerInventoryClicks`, `onPlayerInventoryClick`, `onClose`. `GuiButton.builder()` with `onLeft/onRight/onShiftLeft/...`. `ItemTemplate.from(section, default)` reads a configurable button; `plugin.gui()` (the plugin's gui.yml) gives `template`, `material`, `filler`, `back`, `close`, `costLines(price)` |
| `command` | `BambooCommand`, `SubCommand`, `CommandContext`, `ReloadCommand` | Root command with sub-commands, automatic help, permission checks, permission-aware tab completion. `onNoArgsPlayer(permission, player -> ...)` opens a menu on `/name`; `ctx.knownPlayer(input, player -> ...)` resolves an online or offline player without blocking (else `player-unknown`) |
| `text` | `Messages`, `Text`, `PapiHook` | messages.yml access (`send`, `get`, `lines`, `raw`); colours and `{placeholder}` replacement |
| `input` | `ChatInput` (`BambooCore.get().chatInput()`) | `prompt(plugin, player, text, onInput, onCancel)` (menus: `ask(...)`); `ChatInput.isClear(text)` for none/clear/default/- |
| `economy` | `Currency`, `CurrencyRegistry`, `Price`, `Cost`, `Transactions`, `Worth`, `gui.PriceEditorGui` | Register currencies (`currencies().register(plugin, currency)`, removed automatically when your plugin disables); parse prices; `Transactions.purchase(player, price, registry, action)` = check, charge, run, refund on failure; edit any price in game. `worth().price(material)`: EssentialsX's worth.yml price (null if not listed), read and watched by bbCore once for every plugin; `worth().onChange(plugin, runnable)` runs after a `/setworth` (API 9) |
| `config` | `YamlFile`, `ConfigUpdater`, `FileWatcher` | Extra YAML files with async save; add new default keys; auto-reload with own-write detection |
| `storage` | `AsyncWriter` (`BambooCore.get().writer()`), `SqlDatabase`, `PlayerFiles<T>` | Ordered background file writes (atomic: temp file + move); SQLite helper; one cached `<uuid>.yml` per player, saved on every change, safe for offline edits |
| `hologram` | `HologramService`, `Hologram`, `OwnedHologram` | `holograms().create(plugin, location, lines)`: chunk-aware text displays. `create(..., false)` + `show(player)` / `hide(player)` = seen only by chosen players (API 3); `exclude(uuid)` hides one from a player while everyone else sees it (API 8). `createOwned(plugin, location, owner, ownerLines, othersLines, visibleByDefault)`: the owner reads one text and everyone else another, e.g. with "Owner: Steve" (API 8). Who sees what is kept across chunk reloads and players logging out and back in |
| `item` | `ItemBuilder`, `Skulls` | Item creation (names, lore, glint, flags, PDC, heads from Base64 or, since API 3, a texture URL) |
| `compat` | `ServerVersion`, `ClientVersion` | Server version; client protocol through ViaVersion |
| `scheduler` | `Tasks` | `sync/later/timer/async` that become no-ops once the plugin is disabled |
| `util` | `Players`, `Numbers`, `Durations`, `Cooldowns`, `BlockPos`, `ChunkPos`, `SoundEffect` | Give-or-drop, inventory space, async name→player lookups, online names, number formatting, cooldowns, positions, `"key volume pitch"` sounds from config |
| `update` | `UpdateChecker`, `Versions` | SpigotMC version check |

**API versions:** `BambooCore.API_VERSION` goes up when a public API is added (2 = `FileWatcher`, 3 = per-player hologram visibility and `Skulls.fromTextureUrl`, 4 = `gui()`/`GuiConfig`, `reloadAll`/`setAutoReload`, menu and command helpers, `PlayerFiles`, `SoundEffect`, 5 = `PluginFolders`: every plugin's folder inside `plugins/bbPlugins/`, 6 = `startupSummary()` and the startup message, 7 = `reloadChecked()` and `FileWatcher.yamlErrors(folder)`: reloads that skip broken files, 8 = `OwnedHologram`, `Hologram#exclude` and `show(UUID)`, 9 = `Worth`: EssentialsX's worth.yml prices). Compare with `BambooCore.apiVersion()` (a method, because constants are inlined into dependents at compile time) — `BambooPlugin` does it for you via `requiredCoreApi()`.

**Rules worth knowing** (details in `system_architecture.md`):

- bStats is shaded once, in bbCore (`it.bamboo.core.libs.bstats`). Don't add bStats to a plugin's pom; return your id from `bStatsId()`.
- Write files through `AsyncWriter` or `YamlFile.saveAsync()` so auto-reload recognises your own saves.
- Never open or close menus directly from a click handler; `open()`/`close()` defer themselves, and `navigate()` is the clean way.
- Everything except file I/O runs on the main thread.
- `@EventHandler` methods are package-private (`void onJoin(...)`, not `public void`). Paper turns public handlers of public classes into generated classes kept in a static map it never clears, so after a `/reload` the whole old plugin stays in memory, once per reload. Every module's `ReloadSafetyTest` fails the build on a public one (`ListenerCheck.leakingHandlers(Path.of("target", "classes"))`).
- Threads you start must stop in `onBambooDisable()`; a running thread keeps the old plugin in memory after a reload (bStats is shut down for you).

### 11.5 Tests

`mvn test` runs 274 unit tests without a server: text and colours, version comparison, price parsing, XP math, YAML error messages and finding broken files before a reload, moving plugin folders into `bbPlugins`, the startup message's layout, reading EssentialsX's worth.yml, and that no plugin has an event handler that would keep it in memory after a `/reload` (every module); level tracks, virtual storage math, loot rolling (bbSpawners); trophy file round trips, the Trophies 2.x import and RGB parsing (bbTrophies); XP curves, reward states, passes.yml and player file round trips, dates (bbBattlepass); blackjack, baccarat and roulette rules, slot line evaluation with wilds and scatters, exact RTP checked against simulation, crash and plinko odds, the crash growth curve, the blackjack shoe's reshuffle rules, the wheel's spin path, the RTP of every shipped default, animation timelines and their holds for the player's clicks, the shipped gui.yml (bbCasino); the price model (unpredictable, as volatile as configured, drift and news), price history at every resolution and chart columns, the block and text chart layouts, trade rounding, portfolio profits and the shipped files (bbStocks); voting rules (one or several choices, final votes, ties), when results show, poll files read back, lengths, question wrapping and that every message exists (bbPolls); harvests over time, fertilizer, full storage, auto-sell, the away limit, the item filter, auto-smelt and auto-block (also in a full storage), storage and drop parsing, field shapes, where each crop grows (farmland only for wheat, water beside sugar cane, cactus spacing, rows of melon stems with room for the fruit) and the old minions.yml, sell prices from worth.yml and config.yml, upgrades and the shipped files (bbMinions). Server-side behaviour (menus, events, placement, items) needs testing in game.

---

## 12. Troubleshooting and FAQ

**Where are the config files?** In `plugins/bbPlugins/<plugin>/`, e.g. `plugins/bbPlugins/bbCasino/config.yml`. A folder still in `plugins/` directly means the plugin couldn't move it: the console says why at start-up (usually a file kept open by another program); stop the server and move it into `plugins/bbPlugins/` by hand.

**A plugin doesn't start.** Read the console. "bbCore is not enabled" → install bbCore. "needs bbCore API 4+" → update bbCore to the same release as the plugin.

**My edit to a .yml file isn't applied.** Look for a YAML error in the console (admins also get it in chat). Until the file is fixed, the previous version stays in use. Indentation must use spaces.

**A new option from an update is missing.** It is added automatically, except in the files listed in [2.3](#23-config-files-update-themselves). Compare with the default in the jar, or delete the file to regenerate it.

**The server uses a lot of memory (RAM).** Measured on Paper 1.20.6 after a full garbage collection: the eight Bamboo plugins together take about 10 MB (about 7 MB of data and 3.5 MB of classes) on a server whose live data is about 260 MB with EssentialsX and Vault. What a hosting panel shows is mostly the Java heap, not what is in use: Java grows its heap towards `-Xmx` and rarely hands memory back, so a server started with `-Xmx4G` often shows 3 GB or more while holding a few hundred MB of live data. Set `-Xms`/`-Xmx` to what the server needs and use a profiler such as spark (`/spark heapsummary`) to see what is actually used.

Don't use `/reload` (or `/reload confirm`). After one, every plugin with public event handlers (EssentialsX and Vault included) stays in memory, one more copy each time until a restart: in the test above three reloads added about 40 MB of live data and the heap grew from 0.6 to 1 GB. The Bamboo plugins don't stay behind any more. For config changes use `/bbcore reload all` (or `/<plugin> reload`); for new plugin jars, restart the server. bbCore warns in the console when the server was started by `/reload`.

**Players can do things they shouldn't, or locked upgrades are free.** You are probably testing as an operator ([2.9](#29-operators-and-permissions)).

**Stacked spawners don't spawn more mobs.** Normal spawners are capped at `stacking.max-spawn-count` (24 by default); the delay never changes with the stack. See [the stacking table](#stacking).

**A broken spawner lost its virtual storage.** Expected: the item keeps the mob and level only; features belong to the block. With `items-on-break: BLOCK`, a spawner can't be broken while it still holds items.

**Money prices show as unavailable.** Install Vault (or VaultUnlocked) **and** an economy plugin; check `/bbcore currencies`.

**A custom currency (tokens, gems) shows as unavailable or every payment fails.** Run `/bbcore testcurrency custom:<key>`. If the placeholder prints itself (e.g. `coinsengine_balance_raw_gems`), its PlaceholderAPI expansion is missing or the name is wrong. If *Give* or *Take* fails, run the command from the console by hand. If it works there, the placeholder updates late or prints a shortened number: use the raw placeholder or set `verify: false`. See [Custom currencies](#custom-currencies).

**Trophy particles don't show for some players.** Clients below `particles.min-client-protocol` are skipped when ViaVersion is installed; set it to `0` to send to everyone.

**Everyone gets premium battle pass rewards.** Operators have every permission, including `bbbattlepass.premium.<pass>`. Test with a non-op account, and check that no group has `bbbattlepass.premium.*` or `*`.

**Players don't get playtime XP.** XP only goes to *active* passes (enabled, between start and end), needs `bbbattlepass.earn.playtime`, and with `require-movement: true` only counts minutes in which the player moved the camera.

**A battle pass reward says "can't be given right now".** It pays a currency that is unknown or unavailable (e.g. `vault` without an economy plugin). Check `/bbcore currencies`; the console names the currency. Nothing was marked as claimed.

**A casino game says the currency is not available.** The game's `currency` (default `vault`) needs Vault and an economy plugin, or the plugin behind it; check `/bbcore currencies`. Nothing was taken.

**A player says the server took their casino bet during a crash.** It is refunded automatically on their next join (the console logged the interrupted round at startup). Money the casino owes is kept in `ledger.yml` until paid.

**I changed the casino payouts and want to know if the house still wins.** Run `/casino rtp`: every game, wheel, Plinko board and slot machine below 100% keeps money with the house on average. `/casino house` shows what actually happened so far.

**Two plugins fight over `/trophies`.** The old Trophies jar is still installed; remove it after the import.

**Command aliases `/pcore` and `/pspawners`?** Short aliases kept from the plugins' earlier names; they work like `/bbcore` and `/spawners`.
