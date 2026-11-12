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
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * Shop icons as mob heads ({@code gui.yml -> shop-category.icons: HEAD} and {@code mob-heads}).
 * <p>
 * A head can be a block ({@code ZOMBIE_HEAD}), a texture URL or base64 value, or a player name such as Mojang's
 * {@code MHF_Pig}. Names need their skin looked up once from Mojang: that runs in the background, the result is
 * cached in {@code cache/heads.yml} (so restarts and Mojang outages don't matter), and open shop menus refresh when
 * it arrives. Until then, and for any mob without a head, the spawn egg is shown.
 */
public final class MobHeads {

    /** The "icon style" of the shop. */
    public enum Style {HEAD, EGG}

    private static final Pattern PLAYER_NAME = Pattern.compile("[A-Za-z0-9_]{3,16}");

    private final BambooSpawners plugin;
    private final File cacheFile;
    private final Map<EntityType, String> configured = new EnumMap<>(EntityType.class);
    /** lower-case player name -> skin URL */
    private final Map<String, String> skins = new ConcurrentHashMap<>();
    private final Set<String> pending = ConcurrentHashMap.newKeySet();
    private final Set<String> failed = ConcurrentHashMap.newKeySet();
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
            String url = skins.get(value.toLowerCase(Locale.ROOT));
            if (url != null) return Skulls.fromTextureUrl(url);
            lookup(value);
            return egg;
        }
        return Skulls.fromBase64(value);
    }

    private static boolean isPlayerName(String value) {
        return PLAYER_NAME.matcher(value).matches() && Material.matchMaterial(value) == null;
    }

    /** Asks Mojang for this player's skin (once per name per reload), off the main thread. */
    private void lookup(String name) {
        String key = name.toLowerCase(Locale.ROOT);
        if (skins.containsKey(key) || failed.contains(key) || !pending.add(key)) return;
        PlayerProfile profile;
        try {
            profile = Bukkit.createPlayerProfile(name);
        } catch (IllegalArgumentException e) {
            pending.remove(key);
            failed.add(key);
            return;
        }
        profile.update().whenComplete((updated, error) -> plugin.tasks().sync(() -> {
            pending.remove(key);
            URL skin = updated == null ? null : updated.getTextures().getSkin();
            if (error != null || skin == null) {
                failed.add(key);
                plugin.getLogger().warning("Could not get the head of '" + name + "' from Mojang"
                        + (error != null ? " (" + error.getClass().getSimpleName() + ")" : " (no such player or no skin)")
                        + "; the shop shows the spawn egg instead.");
                return;
            }
            skins.put(key, skin.toString());
            saveCache();
            for (ShopCategoryMenu menu : BambooCore.get().guis().openOfType(ShopCategoryMenu.class)) menu.refresh();
        }));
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
