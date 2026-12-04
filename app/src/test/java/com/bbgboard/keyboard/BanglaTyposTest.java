package com.bbgboard.keyboard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.BufferedReader;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import org.junit.Test;

public class BanglaTyposTest {

    @Test
    public void fixesKnownMisspellings() {
        assertEquals("পরিষ্কার", BanglaTypos.get("পরিস্কার"));
        assertNull(BanglaTypos.get("পরিষ্কার"));
        assertNull(BanglaTypos.get("আমি"));
    }

    @Test
    public void entriesAreNormalizedAndChangeTheWord() {
        assertEquals(28, BanglaTypos.all().size());
        for (Map.Entry<String, String> e : BanglaTypos.all().entrySet()) {
            assertEquals(e.getKey(), Normalizer.normalize(e.getKey(), Normalizer.Form.NFC));
            assertEquals(e.getValue(), Normalizer.normalize(e.getValue(), Normalizer.Form.NFC));
            assertFalse(e.getKey().equals(e.getValue()));
        }
    }

    @Test
    public void phoneticTypingProducesTheMisspellingsWeFix() {
        assertTrue(BanglaTypos.get(BanglaPhoneticEngine.transliterate("akangkha")) != null);
        assertTrue(BanglaTypos.get(BanglaPhoneticEngine.transliterate("poriskar")) != null);
    }

    @Test
    public void misspellingsNeverBelongToAnyBundledDictionary() throws Exception {
        for (String lang : new String[]{"ar", "bn", "en", "es", "fr", "hi", "id", "ur"}) {
            Set<String> words = new HashSet<>();
            try (BufferedReader r = new BufferedReader(new InputStreamReader(
                    new FileInputStream("src/main/assets/dict_" + lang + ".txt"), StandardCharsets.UTF_8))) {
                String line;
                while ((line = r.readLine()) != null) {
                    line = line.trim();
                    if (!line.isEmpty()) words.add(Normalizer.normalize(line.split("\\s+")[0], Normalizer.Form.NFC));
                }
            }
            for (String typo : BanglaTypos.all().keySet()) {
                assertFalse(typo + " is a word in " + lang, words.contains(typo));
            }
        }
    }
}
