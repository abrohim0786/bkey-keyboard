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
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.junit.Test;

public class GermanTyposTest {

    private static String fold(String w) {
        return w.toLowerCase(Locale.ROOT);
    }

    private static Set<String> dictionary(String lang) throws Exception {
        Set<String> words = new HashSet<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(
                new FileInputStream("src/main/assets/dict_" + lang + ".txt"), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                line = line.trim();
                if (!line.isEmpty()) words.add(fold(line.split("\\s+")[0]));
            }
        }
        return words;
    }

    @Test
    public void fixesKnownMisspellings() {
        assertEquals("Standard", GermanTypos.get("standart"));
        assertEquals("dass", GermanTypos.get("daß"));
        assertEquals("gar nicht", GermanTypos.get("garnicht"));
        assertNull(GermanTypos.get("dass"));
        assertNull(GermanTypos.get("das"));
        // Swiss and Austrian spellings are real words there and are never changed.
        assertNull(GermanTypos.get("ausser"));
        assertNull(GermanTypos.get("strasse"));
    }

    @Test
    public void keysAreFoldedAndChangeTheWord() {
        for (Map.Entry<String, String> e : GermanTypos.all().entrySet()) {
            assertEquals(fold(e.getKey()), e.getKey());
            assertFalse(e.getKey().equals(fold(e.getValue())));
        }
    }

    @Test
    public void misspellingsNeverBelongToAnyBundledDictionary() throws Exception {
        for (String lang : new String[]{"ar", "bn", "en", "es", "fr", "hi", "id", "ur", "pt", "pt_br", "ru", "de"}) {
            Set<String> words = dictionary(lang);
            for (String typo : GermanTypos.all().keySet()) {
                assertFalse(typo + " is a word in " + lang, words.contains(typo));
            }
        }
    }

    @Test
    public void correctionsAreGermanWords() throws Exception {
        Set<String> de = dictionary("de");
        for (String fix : GermanTypos.all().values()) {
            for (String w : fix.split(" ")) {
                assertTrue(fix + " is not in the German list", de.contains(fold(w)));
            }
        }
    }

    @Test
    public void germanListStaysWithinLimits() throws Exception {
        Set<String> de = dictionary("de");
        assertTrue(de.size() <= 30000);
        // Nouns keep their capital in the list; the vulgar words of the safety rule are gone.
        assertTrue(de.contains("haus"));
        assertFalse(de.contains("scheiße"));
    }
}
