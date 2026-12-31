package com.bbgboard.keyboard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import org.junit.Test;

public class RomanianTyposTest {

    private static Set<String> lines(File f) throws Exception {
        Set<String> words = new HashSet<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(
                new FileInputStream(f), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                line = line.trim();
                if (!line.isEmpty()) words.add(line.split("\\s+")[0]);
            }
        }
        return words;
    }

    @Test
    public void fixesWordsTypedWithoutTheirDiacritics() {
        assertEquals("știu", RomanianTypos.get("stiu"));
        assertEquals("mulțumesc", RomanianTypos.get("multumesc"));
        assertEquals("niciodată", RomanianTypos.get("niciodata"));
        assertNull(RomanianTypos.get("știu"));
        // Real words of their own are never changed.
        assertNull(RomanianTypos.get("sa"));
        assertNull(RomanianTypos.get("fata"));
        assertNull(RomanianTypos.get("plecam"));
        assertNull(RomanianTypos.get("mai"));
    }

    @Test
    public void misspellingsAreNotWordsInAnyLanguageAndFixesAreUkrainian() throws Exception {
        Set<String> uk = lines(new File("src/main/assets/dict_ro.txt"));
        Set<String> all = new HashSet<>();
        // Not Hungarian: a few of its words look the same ("esti", "mily"), and these fixes work only on
        // their own keyboard; the spell checker leaves such a word alone while Hungarian is on.
        File[] dicts = new File("src/main/assets").listFiles((d, n) -> n.startsWith("dict_") && !n.equals("dict_hu.txt"));
        for (File f : dicts) for (String w : lines(f)) all.add(w.toLowerCase());
        for (Map.Entry<String, String> e : RomanianTypos.all().entrySet()) {
            assertEquals(PredictionEngine.fold(e.getKey()), e.getKey());
            assertTrue(e.getKey(), e.getKey().length() >= 3);
            assertFalse(e.getKey() + " is a word in a dictionary", all.contains(e.getKey()));
            assertTrue(e.getValue() + " is not in the Romanian list", uk.contains(e.getValue()));
            assertEquals(e.getKey(), PredictionEngine.stripRomanianLetters(e.getValue()));
        }
    }

    @Test
    public void keySlipsAreNotWordsAndFixesAreUkrainian() throws Exception {
        Set<String> uk = lines(new File("src/main/assets/dict_ro.txt"));
        Set<String> all = new HashSet<>();
        File[] dicts = new File("src/main/assets").listFiles((d, n) -> n.startsWith("dict_"));
        for (File f : dicts) for (String w : lines(f)) all.add(w.toLowerCase());
        try (BufferedReader r = new BufferedReader(new InputStreamReader(
                new FileInputStream("src/main/assets/keytypos_ro.txt"), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                String[] p = line.split("\t");
                assertEquals(line, 2, p.length);
                assertFalse(line, all.contains(p[0]));
                assertTrue(line, uk.contains(p[1]));
                assertEquals(line, p[0].charAt(0), p[1].charAt(0));
            }
        }
    }
}
