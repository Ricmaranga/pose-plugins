package it.bamboo.core.item;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.profile.PlayerProfile;
import org.bukkit.profile.PlayerTextures;

import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Custom-texture player heads from a base64 texture value (the format sites like minecraft-heads.com give).
 * Built heads are cached per texture; callers always receive a clone.
 */
public final class Skulls {

    private static final Pattern URL_PATTERN = Pattern.compile("\"url\"\\s*:\\s*\"([^\"]+)\"");
    private static final Map<String, ItemStack> CACHE = new ConcurrentHashMap<>();

    private Skulls() {
    }

    /** @return a textured head, or a plain player head if the texture is blank or invalid. */
    public static ItemStack fromBase64(String base64) {
        if (base64 == null || base64.isBlank()) return new ItemStack(Material.PLAYER_HEAD);
        ItemStack cached = CACHE.computeIfAbsent(base64, Skulls::build);
        return cached.clone();
    }

    private static ItemStack build(String base64) {
        ItemStack skull = new ItemStack(Material.PLAYER_HEAD);
        if (!(skull.getItemMeta() instanceof SkullMeta meta)) return skull;
        try {
            String json = new String(Base64.getDecoder().decode(base64.trim()), StandardCharsets.UTF_8);
            Matcher m = URL_PATTERN.matcher(json);
            if (!m.find()) return skull;
            URL url = URI.create(m.group(1)).toURL();
            // Deterministic UUID: the same texture always yields the same profile, so heads stack.
            UUID id = UUID.nameUUIDFromBytes(base64.getBytes(StandardCharsets.UTF_8));
            PlayerProfile profile = Bukkit.createPlayerProfile(id, "BambooHead");
            PlayerTextures textures = profile.getTextures();
            textures.setSkin(url);
            profile.setTextures(textures);
            meta.setOwnerProfile(profile);
            skull.setItemMeta(meta);
        } catch (IllegalArgumentException | java.net.MalformedURLException e) {
            // invalid base64 or URL: fall back to a plain head rather than failing the whole GUI
        }
        return skull;
    }
}
