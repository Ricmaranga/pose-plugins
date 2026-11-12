package it.bamboo.core.compat;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ServerVersionTest {

    @Test
    void parsesBukkitVersionStrings() {
        ServerVersion v = ServerVersion.parse("1.21.4-R0.1-SNAPSHOT");
        assertEquals(1, v.major());
        assertEquals(21, v.minor());
        assertEquals(4, v.patch());
        assertEquals("1.21.0", ServerVersion.parse("1.21-R0.1-SNAPSHOT").toString());
    }

    @Test
    void protocolTable() {
        assertEquals(766, ServerVersion.parse("1.20.6").protocol());
        assertEquals(767, ServerVersion.parse("1.21.1").protocol());
        assertEquals(768, ServerVersion.parse("1.21.3").protocol());
        assertEquals(769, ServerVersion.parse("1.21.4").protocol());
        assertEquals(772, ServerVersion.parse("1.21.8").protocol());
    }

    @Test
    void comparesVersions() {
        ServerVersion v = ServerVersion.parse("1.21.4");
        assertTrue(v.isAtLeast(1, 20, 6));
        assertTrue(v.isAtLeast(1, 21, 4));
        assertFalse(v.isAtLeast(1, 21, 5));
    }
}
