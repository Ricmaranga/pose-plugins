package it.bamboo.spawners.service;

import it.bamboo.core.BambooCore;
import it.bamboo.core.item.Skulls;
import it.bamboo.spawners.BambooSpawners;
import it.bamboo.spawners.gui.ShopCategoryMenu;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.EntityType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.profile.PlayerProfile;

import java.io.File;
import java.net.URL;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * Shop icons as mob heads ({@code gui.yml -> shop-category.icons: HEAD} and {@code mob-heads}).
 * <p>
 * A head can be a block ({@code ZOMBIE_HEAD}), a texture URL or base64 value, or a player name. Mojang's official
 * {@code MHF_} heads are built in. Other names need their skin looked up once from Mojang: one at a time in the
 * background (Mojang rate-limits bursts), retried twice, cached in {@code cache/heads.yml} so restarts and Mojang
 * outages don't matter, and open shop menus refresh when it arrives. Until then, and for any mob without a head,
 * the spawn egg is shown.
 */
public final class MobHeads {

    /** The "icon style" of the shop. */
    public enum Style {HEAD, EGG}

    private static final Pattern PLAYER_NAME = Pattern.compile("[A-Za-z0-9_]{3,16}");

    /**
     * Skins of Mojang's official MHF_ heads, fetched once from Mojang's session server, so these names never need a
     * lookup. Mojang rate-limits profile lookups hard (a burst of ~15 already gets HTTP 429), which broke them.
     */
    private static final Map<String, String> BUILT_IN = Map.ofEntries(
            Map.entry("mhf_blaze", "http://textures.minecraft.net/texture/d06e342f90ec538aaa1552b224f264a040840902e126d91ece6139aa5b3c7cc3"),
            Map.entry("mhf_cavespider", "http://textures.minecraft.net/texture/77b07063a6874fa3e22548e02062bd733c25885929809624180aebb851557f6a"),
            Map.entry("mhf_chicken", "http://textures.minecraft.net/texture/916b8e98389c541bb36453850bcbd1f7bc5a57da62dcc505060409737ec5b72a"),
            Map.entry("mhf_cow", "http://textures.minecraft.net/texture/d0e4e6fbf5f3dcf94422a1f319448f152369d179dbfbcdf00e5bfe8495fa977"),
            Map.entry("mhf_enderman", "http://textures.minecraft.net/texture/1b09a3752510e914b0bdc9096b392bb359f7a8e8a9566a02e7f66faff8d6f89e"),
            Map.entry("mhf_ghast", "http://textures.minecraft.net/texture/4a4e42eb15a08813a6a6f61f10aa288019fa0fae106a2953ddb46f77ee2d77f"),
            Map.entry("mhf_golem", "http://textures.minecraft.net/texture/1c6cd7202c34e78f3073090349f7d973b288af5e5b7334dd249010b3f27078f9"),
            Map.entry("mhf_lavaslime", "http://textures.minecraft.net/texture/d90d61e8ce9511a0a2b5ea2742cb1ef36131380ed4129e1b163ce8ff000de8ea"),
            Map.entry("mhf_mushroomcow", "http://textures.minecraft.net/texture/123cfc5582454fcf9906f841fda2cc6ae896cf455821c4ada1998de70877cc86"),
            Map.entry("mhf_ocelot", "http://textures.minecraft.net/texture/118b6b79783368dfe0042985110da366f9c788b45097a3ea6d0d9a753e9f42c6"),
            Map.entry("mhf_pig", "http://textures.minecraft.net/texture/a562a37b871f964bfc3e1311ea672aaa03984a5dc472154a34dc25af157e382b"),
            Map.entry("mhf_pigzombie", "http://textures.minecraft.net/texture/916d167c5744ed14ebc02f447f32614059362b7d2ecb808ff06165d2c343bef2"),
            Map.entry("mhf_sheep", "http://textures.minecraft.net/texture/7ca38ccf417e99ca9d47eeb15a8a30edb1507aa52b678c220c717c474aa6fe3e"),
            Map.entry("mhf_slime", "http://textures.minecraft.net/texture/86c27b013f1bf3344869e81e5c610027bc45ec5b79514fdc96e01df1b7e3a387"),
            Map.entry("mhf_spider", "http://textures.minecraft.net/texture/f61a49541a836aa8f4f76e0d4cb2ff04888c62f9411ea10cbacf1f2a54424240"),
            Map.entry("mhf_squid", "http://textures.minecraft.net/texture/5e89101d5cc74aa458021a060f6289a51a35a7d34d8caddfc3cdf3b2c9a071a"),
            Map.entry("mhf_villager", "http://textures.minecraft.net/texture/b4bd832813ac38e68648938d7a32f6ba29801aaf317404367f214b78b4d4754c"));

    /** Ticks between two Mojang lookups, and the retry delays (ticks) after a failed one. */
    private static final long LOOKUP_SPACING = 30L;
    private static final long[] RETRY_DELAYS = {200L, 1200L};

    private final BambooSpawners plugin;
    private final File cacheFile;
    private final Map<EntityType, String> configured = new EnumMap<>(EntityType.class);
    /** lower-case player name -> skin URL */
    private final Map<String, String> skins = new ConcurrentHashMap<>();
    private final Set<String> pending = ConcurrentHashMap.newKeySet();
    private final Set<String> failed = ConcurrentHashMap.newKeySet();
    // Lookups run one at a time, LOOKUP_SPACING apart (main thread only).
    private final Deque<String> queue = new ArrayDeque<>();
    private final Map<String, Integer> attempts = new HashMap<>();
    private boolean lookupRunning;
    private Style style = Style.HEAD;

    public MobHeads(BambooSpawners plugin) {
        this.plugin = plugin;
        this.cacheFile = new File(plugin.getDataFolder(), "cache" + File.separator + "heads.yml");
        loadCache();
    }

    /** Re-reads gui.yml and starts the lookups for names not cached yet. */
    public void reload() {
        configured.clear();
        failed.clear();
        attempts.clear();
        String s = plugin.guiConfig().string("shop-category.icons", "HEAD").trim().toUpperCase(Locale.ROOT);
        style = "EGG".equals(s) ? Style.EGG : Style.HEAD;
        ConfigurationSection sec = plugin.guiConfig().section("mob-heads");
        if (sec == null) return;
        for (String key : sec.getKeys(false)) {
            EntityType type;
            try {
                type = EntityType.valueOf(key.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                plugin.getLogger().warning("gui.yml mob-heads: unknown mob '" + key + "'; skipped.");
                continue;
            }
            String value = sec.getString(key, "").trim();
            if (value.isEmpty()) continue;
            configured.put(type, value);
        }
        if (style == Style.HEAD) {
            for (String value : configured.values()) {
                if (isPlayerName(value)) lookup(value);
            }
        }
    }

    /** The shop icon of a mob: its head, or the spawn egg. Always a new item. */
    public ItemStack icon(EntityType type) {
        ItemStack egg = new ItemStack(Names.eggOf(type));
        if (style == Style.EGG) return egg;
        String value = configured.get(type);
        if (value == null || value.equalsIgnoreCase("EGG")) return egg;
        Material block = Material.matchMaterial(value);
        if (block != null) return block.isItem() ? new ItemStack(block) : egg;
        if (value.regionMatches(true, 0, "http", 0, 4)) return Skulls.fromTextureUrl(value);
        if (isPlayerName(value)) {
            String url = skinOf(value);
            if (url != null) return Skulls.fromTextureUrl(url);
            lookup(value);
            return egg;
        }
        return Skulls.fromBase64(value);
    }

    /** The built-in skin URL for a name, or null (for tests). */
    static String builtIn(String name) {
        return BUILT_IN.get(name.toLowerCase(Locale.ROOT));
    }

    private String skinOf(String name) {
        String key = name.toLowerCase(Locale.ROOT);
        String url = BUILT_IN.get(key);
        return url != null ? url : skins.get(key);
    }

    private static boolean isPlayerName(String value) {
        return PLAYER_NAME.matcher(value).matches() && Material.matchMaterial(value) == null;
    }

    /** Queues a Mojang lookup of this player's skin (built-in and cached names never get one). */
    private void lookup(String name) {
        String key = name.toLowerCase(Locale.ROOT);
        if (skinOf(name) != null || failed.contains(key) || !pending.add(key)) return;
        queue.add(name);
        pump();
    }

    /** Starts the next queued lookup unless one is running; the next one waits LOOKUP_SPACING after it ends. */
    private void pump() {
        if (lookupRunning || queue.isEmpty()) return;
        String name = queue.poll();
        String key = name.toLowerCase(Locale.ROOT);
        PlayerProfile profile;
        try {
            profile = Bukkit.createPlayerProfile(name);
        } catch (IllegalArgumentException e) {
            pending.remove(key);
            failed.add(key);
            pump();
            return;
        }
        lookupRunning = true;
        profile.update().whenComplete((updated, error) -> plugin.tasks().sync(() -> {
            URL skin = updated == null ? null : updated.getTextures().getSkin();
            if (error == null && skin != null) {
                pending.remove(key);
                attempts.remove(key);
                skins.put(key, skin.toString());
                saveCache();
                for (ShopCategoryMenu menu : BambooCore.get().guis().openOfType(ShopCategoryMenu.class)) menu.refresh();
            } else {
                retryOrGiveUp(name, key, error);
            }
            plugin.tasks().later(() -> {
                lookupRunning = false;
                pump();
            }, LOOKUP_SPACING);
        }));
    }

    /** Mojang answers "too many requests" with an empty profile, so a missing skin is retried before giving up. */
    private void retryOrGiveUp(String name, String key, Throwable error) {
        int done = attempts.merge(key, 1, Integer::sum);
        if (done <= RETRY_DELAYS.length) {
            plugin.tasks().later(() -> {
                queue.add(name);
                pump();
            }, RETRY_DELAYS[done - 1]);
            return;
        }
        pending.remove(key);
        attempts.remove(key);
        failed.add(key);
        plugin.getLogger().warning("Could not get the head of '" + name + "' from Mojang after " + done + " tries"
                + (error != null ? " (" + error.getClass().getSimpleName() + ")" : " (no such player, no skin, or rate-limited)")
                + "; the shop shows the spawn egg. Use a texture URL or base64 value in gui.yml mob-heads instead, "
                + "or /spawners reload to try again.");
    }

    private void loadCache() {
        if (!cacheFile.isFile()) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(cacheFile);
        ConfigurationSection s = y.getConfigurationSection("skins");
        if (s == null) return;
        for (String key : s.getKeys(false)) {
            String url = s.getString(key);
            if (url != null && url.startsWith("http")) skins.put(key.toLowerCase(Locale.ROOT), url);
        }
    }

    private void saveCache() {
        YamlConfiguration y = new YamlConfiguration();
        y.options().setHeader(java.util.List.of("Skins of the player names in gui.yml mob-heads, so they are only looked up once.",
                "Safe to delete: they are looked up again."));
        for (Map.Entry<String, String> e : skins.entrySet()) y.set("skins." + e.getKey(), e.getValue());
        File dir = cacheFile.getParentFile();
        if (!dir.isDirectory() && !dir.mkdirs()) return;
        BambooCore.get().writer().write(cacheFile, y.saveToString());
    }
}
