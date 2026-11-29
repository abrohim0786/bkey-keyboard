package com.bbgboard.keyboard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class SuggestionCaseTest {

    @Test
    public void capitalAtSentenceStartWithNothingTyped() {
        assertEquals("Hello", SuggestionCase.apply("hello", "", true));
        assertEquals("Écoute", SuggestionCase.apply("écoute", "", true));
        assertEquals("hello", SuggestionCase.apply("hello", "", false));
    }

    @Test
    public void followsTheTypedFirstLetter() {
        assertEquals("Hello", SuggestionCase.apply("hello", "H", false));
        assertEquals("Hello", SuggestionCase.apply("hello", "He", true));
        assertEquals("hello", SuggestionCase.apply("hello", "h", true));
        assertEquals("hello", SuggestionCase.apply("hello", "he", false));
    }

    @Test
    public void keepsLearnedCapitalsAndLeavesOthersAlone() {
        assertEquals("Ahmed", SuggestionCase.apply("Ahmed", "a", false));
        assertEquals("iPhone", SuggestionCase.apply("iPhone", "", false));
        assertEquals("me@mail.com", SuggestionCase.apply("me@mail.com", "M", true));
        assertEquals("www.site.com", SuggestionCase.apply("www.site.com", "", true));
        assertEquals("مرحبا", SuggestionCase.apply("مرحبا", "", true));
        assertEquals("123", SuggestionCase.apply("123", "", true));
        assertEquals("", SuggestionCase.apply("", "", true));
        assertNull(SuggestionCase.apply(null, "", true));
    }
}
