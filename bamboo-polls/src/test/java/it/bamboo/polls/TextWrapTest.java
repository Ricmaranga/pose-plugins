package it.bamboo.polls;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TextWrapTest {

    @Test
    void longTextsBreakBetweenWords() {
        List<String> lines = TextWrap.wrap("What should the next big server event be this month?", 20, "&f");
        assertEquals(List.of("&fWhat should the next", "&fbig server event be", "&fthis month?"), lines);
    }

    @Test
    void coloursCarryOverToTheNextLine() {
        List<String> lines = TextWrap.wrap("&eYellow words &lthat keep going on", 12, "");
        assertEquals("&eYellow words", lines.get(0));
        assertTrue(lines.get(1).startsWith("&e&l"), lines.get(1));
    }

    @Test
    void colourCodesDontCountAsLetters() {
        assertEquals(1, TextWrap.wrap("&a&lshort &cand &dsweet", 15, "").size());
        assertTrue(TextWrap.wrap("  ", 10, "").isEmpty());
    }
}
