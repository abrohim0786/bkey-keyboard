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

public class IndonesianTyposTest {

    @Test
    public void fixesKnownMisspellings() {
        assertEquals("apotek", IndonesianTypos.get("apotik"));
        assertEquals("risiko", IndonesianTypos.get("resiko"));
        assertEquals("izin", IndonesianTypos.get("ijin"));
        assertNull(IndonesianTypos.get("apotek"));
        assertNull(IndonesianTypos.get("halo"));
    }

    @Test
    public void entriesAreLowercaseAndChangeTheWord() {
        for (Map.Entry<String, String> e : IndonesianTypos.all().entrySet()) {
            assertEquals(e.getKey(), e.getKey().toLowerCase(java.util.Locale.ROOT));
            assertFalse(e.getKey().equals(e.getValue()));
        }
    }

    @Test
    public void misspellingsNeverBelongToAnotherLanguage() throws Exception {
        for (String lang : new String[]{"ar", "bn", "en", "es", "fr", "hi", "ur"}) {
            Set<String> words = new HashSet<>();
            try (BufferedReader r = new BufferedReader(new InputStreamReader(
                    new FileInputStream("src/main/assets/dict_" + lang + ".txt"), StandardCharsets.UTF_8))) {
                String line;
                while ((line = r.readLine()) != null) {
                    line = line.trim();
                    if (!line.isEmpty()) words.add(line.split("\\s+")[0].toLowerCase(java.util.Locale.ROOT));
                }
            }
            for (String typo : IndonesianTypos.all().keySet()) {
                assertFalse(typo + " is a word in " + lang, words.contains(typo));
            }
        }
        assertTrue(IndonesianTypos.all().size() >= 12);
    }
}
