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

public class FarsiTyposTest {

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
        assertEquals("خواهش", FarsiTypos.get("خاهش"));
        assertEquals("زحمت", FarsiTypos.get("ذحمت"));
        assertEquals("گذشته", FarsiTypos.get("گزشته"));
        assertNull(FarsiTypos.get("خواهش"));
        // Accepted variants and colloquial spellings are never changed.
        assertNull(FarsiTypos.get("اطاق"));
        assertNull(FarsiTypos.get("سوال"));
        assertNull(FarsiTypos.get("میخوام"));
    }

    @Test
    public void keysAreFoldedAndChangeTheWord() {
        for (Map.Entry<String, String> e : FarsiTypos.all().entrySet()) {
            assertEquals(PredictionEngine.fold(e.getKey()), e.getKey());
            assertFalse(e.getKey().equals(e.getValue()));
        }
    }

    @Test
    public void misspellingsNeverBelongToAnyBundledDictionary() throws Exception {
        for (String lang : new String[]{"ar", "bn", "en", "es", "fr", "hi", "id", "ur", "pt", "pt_br", "ru", "de", "fa"}) {
            Set<String> words = dictionary(lang);
            for (String typo : FarsiTypos.all().keySet()) {
                assertFalse(typo + " is a word in " + lang, words.contains(typo));
            }
        }
    }

    @Test
    public void correctionsArePersianWords() throws Exception {
        Set<String> fa = dictionary("fa");
        for (String fix : FarsiTypos.all().values()) {
            assertTrue(fix + " is not in the Persian list", fa.contains(fix));
        }
    }

    @Test
    public void persianListStaysWithinLimits() throws Exception {
        Set<String> fa = dictionary("fa");
        assertTrue(fa.size() <= 25000);
        assertTrue(fa.contains("سلام"));
        // Persian letters only: no Arabic yeh/kaf, no Latin letters or digits, no single letters.
        for (String w : fa) {
            assertFalse(w, w.indexOf('ي') >= 0 || w.indexOf('ك') >= 0);
            assertTrue(w, w.replace("‌", "").length() >= 2);
            for (int i = 0; i < w.length(); i++) {
                char c = w.charAt(i);
                assertTrue(w, c == '‌' || c == 'ً' || (c >= 0x0600 && c <= 0x06FF));
            }
        }
        // The vulgar words of the safety rule are gone.
        assertFalse(fa.contains("کیر"));
        assertFalse(fa.contains("جنده"));
    }
}
