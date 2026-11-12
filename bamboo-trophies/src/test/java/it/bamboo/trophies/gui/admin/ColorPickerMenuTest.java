package it.bamboo.trophies.gui.admin;

import org.bukkit.Color;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class ColorPickerMenuTest {

    @Test
    void parsesAndClampsRgb() {
        assertEquals(Color.fromRGB(255, 128, 0), ColorPickerMenu.parseRgb("255,128,0"));
        assertEquals(Color.fromRGB(255, 0, 7), ColorPickerMenu.parseRgb(" 300 , -4 , 7 "));
    }

    @Test
    void rejectsMalformedInput() {
        assertNull(ColorPickerMenu.parseRgb("255,128"));
        assertNull(ColorPickerMenu.parseRgb("red,green,blue"));
        assertNull(ColorPickerMenu.parseRgb("1,2,3,4"));
    }
}
