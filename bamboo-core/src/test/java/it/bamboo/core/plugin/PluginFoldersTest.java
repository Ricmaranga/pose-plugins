package it.bamboo.core.plugin;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PluginFoldersTest {

    private static final Logger LOG = Logger.getAnonymousLogger();

    @Test
    void theFolderGoesInsideBbPlugins(@TempDir Path plugins) {
        File standard = plugins.resolve("bbCasino").toFile();
        assertEquals(plugins.resolve("bbPlugins").resolve("bbCasino").toFile().getAbsoluteFile(), PluginFolders.target(standard));
        assertNull(PluginFolders.target(plugins.resolve("bbPlugins").resolve("bbCasino").toFile()), "already inside");
        assertTrue(PluginFolders.display(PluginFolders.target(standard)).endsWith("/bbPlugins/bbCasino"));
    }

    @Test
    void theOldFolderIsMovedWithEverythingInIt(@TempDir Path plugins) throws Exception {
        File standard = plugins.resolve("bbCasino").toFile();
        Files.createDirectories(standard.toPath().resolve("data"));
        Files.writeString(standard.toPath().resolve("ledger.yml"), "bets: {}\n");
        Files.writeString(standard.toPath().resolve("data").resolve("x.csv"), "1\n");
        File target = PluginFolders.target(standard);

        assertTrue(PluginFolders.prepare(standard, target, LOG));
        assertFalse(standard.exists());
        assertEquals("bets: {}\n", Files.readString(target.toPath().resolve("ledger.yml")));
        assertTrue(target.toPath().resolve("data").resolve("x.csv").toFile().isFile());
        // The next start finds it in place and moves nothing.
        assertTrue(PluginFolders.prepare(standard, target, LOG));
    }

    @Test
    void whenBothExistTheNewOneIsUsedAndTheOldOneIsLeftAlone(@TempDir Path plugins) throws Exception {
        File standard = plugins.resolve("bbStocks").toFile();
        File target = PluginFolders.target(standard);
        Files.createDirectories(standard.toPath());
        Files.createDirectories(target.toPath());
        Files.writeString(standard.toPath().resolve("old.yml"), "a: 1\n");
        assertTrue(PluginFolders.prepare(standard, target, LOG));
        assertTrue(standard.toPath().resolve("old.yml").toFile().isFile());
        assertFalse(target.toPath().resolve("old.yml").toFile().exists());
    }

    @Test
    void aNewInstallUsesTheNewPlace(@TempDir Path plugins) {
        File standard = plugins.resolve("bbCore").toFile();
        assertTrue(PluginFolders.prepare(standard, PluginFolders.target(standard), LOG));
        assertFalse(standard.exists());
    }

    @Test
    void ifBbPluginsCantBeCreatedThePluginStaysWhereItWas(@TempDir Path plugins) throws Exception {
        File standard = plugins.resolve("bbTrophies").toFile();
        Files.createDirectories(standard.toPath());
        Files.writeString(plugins.resolve("bbPlugins"), "a file in the way");
        assertFalse(PluginFolders.prepare(standard, PluginFolders.target(standard), LOG));
        assertTrue(standard.isDirectory());
    }
}
