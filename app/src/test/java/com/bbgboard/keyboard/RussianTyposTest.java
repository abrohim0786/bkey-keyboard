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

public class RussianTyposTest {

    private static String fold(String w) {
        return w.toLowerCase(Locale.ROOT).replace('ё', 'е');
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
        assertEquals("здравствуйте", RussianTypos.get("здраствуйте"));
        assertEquals("в общем", RussianTypos.get("вообщем"));
        assertNull(RussianTypos.get("здравствуйте"));
        assertNull(RussianTypos.get("щас"));
    }

    @Test
    public void keysAreFoldedAndChangeTheWord() {
        for (Map.Entry<String, String> e : RussianTypos.all().entrySet()) {
            assertEquals(fold(e.getKey()), e.getKey());
            assertFalse(e.getKey().equals(e.getValue()));
        }
    }

    @Test
    public void misspellingsNeverBelongToAnyBundledDictionary() throws Exception {
        for (String lang : new String[]{"ar", "bn", "en", "es", "fr", "hi", "id", "ur", "pt", "pt_br", "ru"}) {
            Set<String> words = dictionary(lang);
            for (String typo : RussianTypos.all().keySet()) {
                assertFalse(typo + " is a word in " + lang, words.contains(typo));
            }
        }
    }

    @Test
    public void correctionsAreRussianWords() throws Exception {
        Set<String> ru = dictionary("ru");
        for (String fix : RussianTypos.all().values()) {
            for (String w : fix.split("[ -]")) {
                assertTrue(fix + " is not in the Russian list", ru.contains(fold(w)));
            }
        }
    }
}
