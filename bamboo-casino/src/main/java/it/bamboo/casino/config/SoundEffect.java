package it.bamboo.casino.config;

import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;

/** A sound from config.yml, written as {@code "key volume pitch"} (volume and pitch optional), or "" for none. */
public record SoundEffect(String key, float volume, float pitch) {

    public static final SoundEffect NONE = new SoundEffect("", 0, 1);

    public static SoundEffect parse(String text) {
        if (text == null || text.isBlank()) return NONE;
        String[] parts = text.trim().split("\\s+");
        float volume = parts.length > 1 ? parse(parts[1], 1f) : 1f;
        float pitch = parts.length > 2 ? parse(parts[2], 1f) : 1f;
        return new SoundEffect(parts[0], Math.max(0, volume), Math.max(0.5f, Math.min(2f, pitch)));
    }

    private static float parse(String s, float def) {
        try {
            return Float.parseFloat(s);
        } catch (NumberFormatException e) {
            return def;
        }
    }

    public void play(Player player) {
        play(player, pitch);
    }

    /** Plays with another pitch (rising tones, e.g. the Plinko ball bouncing down). */
    public void play(Player player, float pitchOverride) {
        if (key.isEmpty() || player == null || !player.isOnline()) return;
        player.playSound(player.getLocation(), key, SoundCategory.MASTER, volume, Math.max(0.5f, Math.min(2f, pitchOverride)));
    }
}
