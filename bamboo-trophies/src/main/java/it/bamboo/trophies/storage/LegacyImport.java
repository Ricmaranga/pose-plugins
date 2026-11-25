package it.bamboo.trophies.storage;

import it.bamboo.core.plugin.PluginFolders;
import it.bamboo.core.storage.AsyncWriter;
import it.bamboo.trophies.BambooTrophies;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * One-time import of a Trophies 2.x installation ({@code plugins/Trophies}) on bbTrophies' first start.
 * <ul>
 *     <li>{@code trophies.yml} and {@code playerdata/*.yml} are copied as they are (same format); existing
 *     bbTrophies files are never overwritten.</li>
 *     <li>{@code showcase.*} and {@code particles.*} settings are copied into config.yml.</li>
 *     <li>Messages are copied into messages.yml only when the admin had changed them; untouched old defaults are
 *     skipped, so the new defaults (with the {@code {prefix}}) stay.</li>
 *     <li>The old folder is only read, never changed. A marker file prevents a second import; delete it to redo.</li>
 * </ul>
 */
public final class LegacyImport {

    static final String MARKER = ".imported-from-trophies";

    /** Trophies 2.x {@code messages.<key>} to bbTrophies messages.yml key. */
    static final Map<String, String> MESSAGE_KEYS = new LinkedHashMap<>();
    /** Trophies 2.0.1 default texts: an old message equal to its default was never customised. */
    static final Map<String, String> OLD_DEFAULTS = new LinkedHashMap<>();

    static {
        message("trophy-unlocked", "trophy.unlocked", "&a✦ You unlocked the trophy: &e{name}&a!");
        message("trophy-placed", "trophy.placed", "&a✦ You placed the trophy &e{name}&a in your showcase!");
        message("trophy-already-placed", "trophy.already-placed", "&cThis trophy is already placed in your showcase.");
        message("trophy-locked", "trophy.locked", "&cYou haven't unlocked this trophy yet!");
        message("trophy-not-found", "trophy.not-found", "&cTrophy not found.");
        message("player-not-found", "player-not-found", "&cPlayer not found.");
        message("no-permission", "command.no-permission", "&cYou don't have permission to do that.");
        message("unlock-success", "unlock.success", "&aSuccessfully unlocked &e{name} &afor &e{player}&a.");
        message("already-unlocked", "unlock.already", "&e{player} &calready has &e{name} &cunlocked.");
        message("give-success", "give.success", "&aGave &e{name} &ato &e{player}&a.");
        message("trophy-received", "trophy.received", "&aYou received the trophy item: &e{name}");
    }

    private static void message(String oldKey, String newKey, String oldDefault) {
        MESSAGE_KEYS.put(oldKey, newKey);
        OLD_DEFAULTS.put(oldKey, oldDefault);
    }

    private LegacyImport() {
    }

    /** Runs the import if {@code plugins/Trophies} exists and it has not been done yet. Call before loading data. */
    public static void runIfNeeded(BambooTrophies plugin) {
        Logger log = plugin.getLogger();
        File dataFolder = plugin.getDataFolder();
        File oldDir = new File(PluginFolders.serverPluginsFolder(plugin), "Trophies");
        File marker = new File(dataFolder, MARKER);
        if (!oldDir.isDirectory() || marker.exists()) return;

        log.info("Found plugins/Trophies: importing your Trophies 2.x data (the old folder is not changed)...");
        try {
            int trophies = copyTrophies(oldDir, dataFolder, log);
            int players = copyPlayerData(oldDir, dataFolder);
            int settings = 0;
            int messages = 0;
            File oldConfigFile = new File(oldDir, "config.yml");
            if (oldConfigFile.isFile()) {
                YamlConfiguration oldConfig = YamlConfiguration.loadConfiguration(oldConfigFile);
                settings = copySettings(oldConfig, plugin.getConfig());
                if (settings > 0) {
                    AsyncWriter.writeNow(new File(dataFolder, "config.yml"), plugin.getConfig().saveToString(), log);
                }
                File messagesFile = new File(dataFolder, "messages.yml");
                YamlConfiguration messagesYaml = YamlConfiguration.loadConfiguration(messagesFile);
                messages = copyMessages(oldConfig, messagesYaml);
                if (messages > 0) {
                    AsyncWriter.writeNow(messagesFile, messagesYaml.saveToString(), log);
                    plugin.messages().reload();
                }
            }
            Files.writeString(marker.toPath(), "Imported from plugins/Trophies on " + LocalDate.now() + ".\n"
                    + "Delete this file and restart to import again (existing trophies.yml and player files are never overwritten).\n");
            log.info("Import done: " + trophies + " trophies, " + players + " players, " + settings
                    + " settings, " + messages + " customised messages. You can now remove the old Trophies jar.");
        } catch (IOException | RuntimeException e) {
            log.log(Level.SEVERE, "Importing plugins/Trophies failed; it will be retried on the next start.", e);
        }
    }

    private static int copyTrophies(File oldDir, File dataFolder, Logger log) throws IOException {
        File from = new File(oldDir, "trophies.yml");
        if (!from.isFile()) return 0;
        File to = new File(dataFolder, "trophies.yml");
        if (to.exists()) {
            log.warning("bbTrophies already has a trophies.yml; the one from plugins/Trophies was not copied.");
            return 0;
        }
        Files.createDirectories(dataFolder.toPath());
        Files.copy(from.toPath(), to.toPath());
        return TrophyCodec.read(YamlConfiguration.loadConfiguration(to)).size();
    }

    private static int copyPlayerData(File oldDir, File dataFolder) throws IOException {
        File from = new File(oldDir, "playerdata");
        File[] files = from.listFiles((dir, name) -> name.endsWith(".yml"));
        if (files == null) return 0;
        File to = new File(dataFolder, "playerdata");
        Files.createDirectories(to.toPath());
        int copied = 0;
        for (File f : files) {
            File target = new File(to, f.getName());
            if (target.exists()) continue;
            Files.copy(f.toPath(), target.toPath());
            copied++;
        }
        return copied;
    }

    /** Copies every {@code showcase.*} and {@code particles.*} value. @return how many values were copied */
    static int copySettings(ConfigurationSection oldConfig, ConfigurationSection newConfig) {
        int copied = 0;
        // Per-slot colours are replaced as a whole, so slots the admin had removed stay removed.
        if (oldConfig.isConfigurationSection("showcase.empty-slot.slots")) newConfig.set("showcase.empty-slot.slots", null);
        for (String root : new String[]{"showcase", "particles"}) {
            ConfigurationSection section = oldConfig.getConfigurationSection(root);
            if (section == null) continue;
            for (String key : section.getKeys(true)) {
                if (section.isConfigurationSection(key)) continue;
                newConfig.set(root + "." + key, section.get(key));
                copied++;
            }
        }
        return copied;
    }

    /** Copies messages the admin had customised. @return how many were copied */
    static int copyMessages(ConfigurationSection oldConfig, ConfigurationSection messages) {
        int copied = 0;
        for (Map.Entry<String, String> e : MESSAGE_KEYS.entrySet()) {
            String value = oldConfig.getString("messages." + e.getKey());
            if (value == null || value.equals(OLD_DEFAULTS.get(e.getKey()))) continue;
            messages.set(e.getValue(), value);
            copied++;
        }
        return copied;
    }
}
