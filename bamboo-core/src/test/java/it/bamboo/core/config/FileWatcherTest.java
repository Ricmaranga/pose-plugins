package it.bamboo.core.config;

import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FileWatcherTest {

    private static String errorOf(String yaml) {
        InvalidConfigurationException e = assertThrows(InvalidConfigurationException.class,
                () -> new YamlConfiguration().loadFromString(yaml));
        return FileWatcher.shortError(e.getMessage());
    }

    @Test
    void reportsLineAndProblemOfARealYamlError() {
        assertEquals("line 2: mapping values are not allowed here", errorOf("a: 1\nb: c: d\n"));
    }

    @Test
    void reportsTheProblemLineForBadIndentation() {
        String error = errorOf("menu:\n  title: x\n rows: 3\n");
        assertEquals("line 3", error.substring(0, 6));
    }

    @Test
    void fallsBackToTheFirstLineWithoutTheExceptionName() {
        assertEquals("Top level is not a Map.", FileWatcher.shortError("org.yaml.snakeyaml.Foo$BarException: Top level is not a Map."));
        assertEquals("invalid YAML", FileWatcher.shortError(null));
    }

    @Test
    void findsTheBrokenFilesAPluginWouldReload(@TempDir Path folder) throws Exception {
        Files.writeString(folder.resolve("config.yml"), "auto-reload: true\nlimits:\n  default: 5\n");
        Files.writeString(folder.resolve("gui.yml"), "menu:\n  title: \"&8Shop\"\n   name: oops\n");
        Files.writeString(folder.resolve("notes.txt"), "not: [yaml");
        Files.createDirectories(folder.resolve("data"));
        Files.writeString(folder.resolve("data").resolve("broken.yml"), "a: [");
        Map<String, String> broken = FileWatcher.yamlErrors(folder);
        assertEquals(1, broken.size(), "only .yml files in the folder itself: " + broken);
        assertTrue(broken.get("gui.yml").startsWith("line 3"), broken.get("gui.yml"));
        assertTrue(FileWatcher.yamlErrors(folder.resolve("missing")).isEmpty());
    }
}
