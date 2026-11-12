package it.bamboo.core.text;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TextTest {

    private static final char S = '§';

    @Test
    void translatesLegacyCodes() {
        assertEquals(S + "aHello " + S + "lWorld", Text.color("&aHello &lWorld"));
    }

    @Test
    void translatesHexCodesToSectionFormat() {
        String expected = "" + S + "x" + S + "f" + S + "f" + S + "0" + S + "0" + S + "a" + S + "a" + "Hi";
        assertEquals(expected, Text.color("&#FF00AAHi"));
    }

    @Test
    void nullBecomesEmpty() {
        assertEquals("", Text.color((String) null));
        assertEquals("", Text.apply(null, "a", 1));
    }

    @Test
    void stripRemovesEverything() {
        assertEquals("Hello World", Text.strip("&a&lHello &#123456World"));
    }

    @Test
    void appliesPlaceholders() {
        assertEquals("Level 3 of 5", Text.apply("Level {level} of {max}", "level", 3, "max", 5));
        assertEquals("No {missing}", Text.apply("No {missing}", "other", 1));
    }

    @Test
    void multiLinePlaceholderExpandsIntoLines() {
        List<String> out = Text.applyLines(List.of("Cost:", "{costs}", "end"), "costs", "a\nb");
        assertEquals(List.of("Cost:", "a", "b", "end"), out);
    }

    @Test
    void prettifiesEnumNames() {
        assertEquals("Zombified Piglin", Text.prettify("ZOMBIFIED_PIGLIN"));
        assertEquals("Pig", Text.prettify("PIG"));
    }
}
