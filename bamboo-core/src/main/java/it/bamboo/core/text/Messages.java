package it.bamboo.core.text;

import it.bamboo.core.config.YamlFile;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.List;

/**
 * A plugin's {@code messages.yml}.
 * <ul>
 *     <li>A message can be a string or a list of lines; an empty string disables the message.</li>
 *     <li>{@code {prefix}} is replaced by the file's {@code prefix} key.</li>
 *     <li>Missing keys fall back to the parent {@code Messages} (BambooCore's file), then to a visible
 *     {@code <missing: key>} marker so the admin can spot and fix it.</li>
 *     <li>PlaceholderAPI placeholders are applied for players when PlaceholderAPI is installed.</li>
 * </ul>
 */
public final class Messages {

    private final YamlFile file;
    private final Messages fallback;
    private String prefix = "";

    public Messages(JavaPlugin plugin, String fileName, Messages fallback) {
        this.file = new YamlFile(plugin, fileName, true);
        this.fallback = fallback;
        loadPrefix();
    }

    public void reload() {
        file.reload();
        loadPrefix();
    }

    private void loadPrefix() {
        prefix = file.get().getString("prefix", "");
    }

    public String prefix() {
        return prefix;
    }

    public boolean has(String key) {
        YamlConfiguration y = file.get();
        return y.contains(key, true) || (fallback != null && fallback.has(key));
    }

    /** Raw (uncoloured, placeholders untouched) lines for a key. */
    public List<String> rawLines(String key) {
        YamlConfiguration y = file.get();
        if (y.isList(key)) return new ArrayList<>(y.getStringList(key));
        if (y.isString(key)) {
            String s = y.getString(key, "");
            List<String> out = new ArrayList<>();
            for (String part : s.split("\n", -1)) out.add(part);
            return out;
        }
        if (fallback != null && fallback.has(key)) return fallback.rawLines(key);
        return List.of("<missing: " + key + ">");
    }

    /** Raw single string (lines joined with newlines), or {@code def} if the key is missing everywhere. */
    public String raw(String key, String def) {
        if (!has(key)) return def;
        return String.join("\n", rawLines(key));
    }

    /** Coloured message with placeholders applied, lines joined by newline. */
    public String get(String key, Object... placeholders) {
        return String.join("\n", lines(key, placeholders));
    }

    /** Coloured lines with placeholders applied (good for item lore). */
    public List<String> lines(String key, Object... placeholders) {
        List<String> raw = rawLines(key);
        List<String> out = new ArrayList<>(raw.size());
        for (String line : raw) out.add(Text.color(Text.apply(line.replace("{prefix}", prefix), placeholders)));
        return out;
    }

    /** Sends a message. Blank messages are skipped, so admins can disable any message by setting it to "". */
    public void send(CommandSender to, String key, Object... placeholders) {
        if (to == null) return;
        List<String> raw = rawLines(key);
        if (raw.isEmpty() || (raw.size() == 1 && raw.get(0).isBlank())) return;
        for (String line : raw) {
            String text = Text.apply(line.replace("{prefix}", prefix), placeholders);
            if (to instanceof Player p) text = PapiHook.apply(p, text);
            to.sendMessage(Text.color(text));
        }
    }

    /** Sends an already-built text with the prefix placeholder resolved and colours applied. */
    public void sendRaw(CommandSender to, String text) {
        if (to == null || text == null || text.isBlank()) return;
        to.sendMessage(Text.color(text.replace("{prefix}", prefix)));
    }
}
