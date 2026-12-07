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

public class TurkishTyposTest {

    private static Set<String> dictionary(String lang) throws Exception {
        Set<String> words = new HashSet<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(
                new FileInputStream("src/main/assets/dict_" + lang + ".txt"), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                line = line.trim();
                if (!line.isEmpty()) words.add(line.split("\\s+")[0]);
            }
        }
        return words;
    }

    @Test
    public void fixesKnownMisspellings() {
        assertEquals("herkes", TurkishTypos.get("herkez"));
        assertEquals("yalnız", TurkishTypos.get("yanlız"));
        assertEquals("maalesef", TurkishTypos.get("malesef"));
        assertNull(TurkishTypos.get("herkes"));
        // Accepted or colloquial spellings, and words typed without Turkish letters, are never changed.
        assertNull(TurkishTypos.get("ilerde"));
        assertNull(TurkishTypos.get("simdi"));
    }

    @Test
    public void keysAreFoldedAndChangeTheWord() {
        for (Map.Entry<String, String> e : TurkishTypos.all().entrySet()) {
            assertEquals(PredictionEngine.fold(e.getKey()), e.getKey());
            assertFalse(e.getKey().equals(e.getValue()));
        }
    }

    @Test
    public void misspellingsNeverBelongToAnyBundledDictionary() throws Exception {
        for (String lang : new String[]{"ar", "bn", "en", "es", "fr", "hi", "id", "ur", "pt", "pt_br", "ru", "de", "fa", "tr"}) {
            Set<String> words = dictionary(lang);
            for (String typo : TurkishTypos.all().keySet()) {
                assertFalse(typo + " is a word in " + lang, words.contains(typo));
            }
        }
    }

    @Test
    public void correctionsAreTurkishWords() throws Exception {
        Set<String> tr = dictionary("tr");
        for (String fix : TurkishTypos.all().values()) {
            assertTrue(fix + " is not in the Turkish list", tr.contains(fix));
        }
    }

    @Test
    public void turkishListStaysWithinLimits() throws Exception {
        Set<String> tr = dictionary("tr");
        assertTrue(tr.size() <= 25000);
        assertTrue(tr.contains("merhaba"));
        assertTrue(tr.contains("İstanbul"));
        for (String w : tr) {
            assertTrue(w, w.length() >= 2);
            for (int i = 0; i < w.length(); i++) {
                assertTrue(w, Character.isLetter(w.charAt(i)));
            }
        }
        // The vulgar words of the safety rule are gone.
        assertFalse(tr.contains("orospu"));
        assertFalse(tr.contains("siktir"));
    }

    @Test
    public void turkishCapitals() {
        assertEquals("İyi", TurkishCase.capitalizeFirst("iyi"));
        assertEquals("Işık", TurkishCase.capitalizeFirst("ışık"));
        assertEquals("İSTANBUL", TurkishCase.upper("istanbul"));
        assertEquals("ışık", TurkishCase.lowerIs("Işık"));
        assertEquals("iyi", TurkishCase.lowerIs("İyi"));
        assertEquals("İstanbul", TurkishCase.fixFirstLetter("istanbul", "Istanbul"));
        assertEquals("ırmak", TurkishCase.fixFirstLetter("Irmak", "irmak"));
        assertEquals("İyi", SuggestionCase.apply("iyi", "İ", false, true));
        assertEquals("Iyi", SuggestionCase.apply("iyi", "I", false, false));
        assertEquals("isik", PredictionEngine.stripTurkishLetters("ışık"));
        assertEquals("simdi", PredictionEngine.stripTurkishLetters("şimdi"));
    }
}
