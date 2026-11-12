package it.bamboo.core.update;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VersionsTest {

    @Test
    void comparesNumericallyNotAlphabetically() {
        assertTrue(Versions.compare("2.10.0", "2.9.3") > 0);
        assertTrue(Versions.compare("2.0.1", "2.1") < 0);
        assertEquals(0, Versions.compare("2.0", "2.0.0"));
    }

    @Test
    void ignoresSuffixes() {
        assertEquals(0, Versions.compare("1.0.0-SNAPSHOT", "1.0.0"));
        assertTrue(Versions.compare("v1.2", "1.1") > 0);
    }
}
