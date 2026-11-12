package it.bamboo.core.config;

import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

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
}
