# Task checklist (plan v2)

## Phase 1: PoseCore
- [x] Parent POM (Java 21, Spigot API 1.20.6, Vault API, bStats, JUnit)
- [x] Plugin layer: PoseCore, PosePlugin, ModuleRegistry
- [x] GUI: PoseGui, GuiButton, PaginatedGui, ConfirmGui, GuiListener, GuiManager, ItemTemplate
- [x] ChatInput
- [x] Text, Messages, ConfigUpdater, YamlFile
- [x] Economy: Currency, CurrencyRegistry, Cost, Price, Transactions, Vault/XP/Item/PlayerPoints currencies
- [x] Price editor GUI + currency picker GUI
- [x] HologramService
- [x] SqlDatabase, Tasks
- [x] Commands: PoseCommand, SubCommand, CommandContext
- [x] Compat: ServerVersion, ClientVersion
- [x] Utils: BlockPos, ChunkPos, Numbers, Durations, Cooldowns, Players
- [x] UpdateChecker, ItemBuilder, Skulls
- [x] Resources: plugin.yml, config.yml, messages.yml

## Phase 2-4: PoseSpawners
- [x] Model: SpawnerData, SpawnerLevel, LevelTrack, VirtualStorage, Availability, AccessRule, UnlockScope
- [x] Config: SpawnersConfig, UpgradeConfig, ShopCatalog, LootTables, SellPrices, GuiConfig
- [x] Storage: SpawnerRepository (SQLite), UnlockRepository
- [x] Managers: Registry, ItemFactory, Applier, AccessService, UnlockService, UpgradeService, StackService, LimitService, VirtualLootTicker, ChestLinkService, HologramController, LootRoller
- [x] Listeners: place, break, interact, explosion, chunk, chest link, spawn
- [x] Player GUIs: SpawnerGui, StorageGui, ShopGui, ShopCategoryGui, ShopPurchaseGui
- [x] Admin GUIs: main, tracks, levels, level editor, features, shop, entity picker, settings
- [x] Commands + API + events
- [x] Resources: plugin.yml, config.yml, upgrades.yml, shop.yml, loot.yml, prices.yml, gui.yml, messages.yml

## Verification
- [x] Consistency compile (javac without the Spigot API, my-code errors only)
- [ ] Full `mvn package` (once the Maven domains are reachable)
- [x] JUnit: Text, version compare, Price parsing, VirtualStorage math, LootRoller bounds, BlockPos
- [x] Review pass against exploit checklist E1-E14

## Phase 5 (next round): Trophies 2.1 migration
- [ ] Not started
