package com.bbgboard.keyboard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.BufferedReader;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import org.junit.Test;

public class EnglishTyposTest {

    private static Set<String> dict(String lang) throws Exception {
        Set<String> words = new HashSet<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(
                new FileInputStream("src/main/assets/dict_" + lang + ".txt"), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                line = line.trim();
                if (!line.isEmpty()) words.add(line.split("\\s+")[0].toLowerCase(java.util.Locale.ROOT));
            }
        }
        return words;
    }

    @Test
    public void fixesKnownMisspellings() {
        assertEquals("unknown", EnglishTypos.get("unkown"));
        assertEquals("know", EnglishTypos.get("knwo"));
        assertNull(EnglishTypos.get("know"));
    }

    @Test
    public void entriesAreLowercaseAndChangeTheWord() {
        for (Map.Entry<String, String> e : EnglishTypos.all().entrySet()) {
            assertEquals(e.getKey(), e.getKey().toLowerCase(java.util.Locale.ROOT));
            assertFalse(e.getKey().equals(e.getValue()));
            assertTrue(e.getKey().length() >= 4);
        }
    }

    @Test
    public void misspellingsAreNeverWordsAndCorrectionsAre() throws Exception {
        Set<String> en = dict("en");
        for (String lang : new String[]{"ar", "bn", "en", "es", "fr", "hi", "id", "ur"}) {
            Set<String> words = lang.equals("en") ? en : dict(lang);
            for (String typo : EnglishTypos.all().keySet()) {
                assertFalse(typo + " is a word in " + lang, words.contains(typo));
            }
        }
        for (String fix : EnglishTypos.all().values()) {
            assertTrue(fix + " is not in dict_en", en.contains(fix));
        }
    }
}
