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

public class CatalanTyposTest {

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
    public void fixesWordsTypedWithoutTheirAccents() {
        assertEquals("perquè", CatalanTypos.get("perque"));
        assertEquals("també", CatalanTypos.get("tambe"));
        assertEquals("després", CatalanTypos.get("despres"));
        assertEquals("pel·lícula", CatalanTypos.get("pellicula"));
        assertNull(CatalanTypos.get("també"));
        // Words that are real without their accent, here or in Spanish, are never changed.
        assertNull(CatalanTypos.get("mes"));
        assertNull(CatalanTypos.get("que"));
        assertNull(CatalanTypos.get("esta"));
        assertNull(CatalanTypos.get("facil"));
        assertNull(CatalanTypos.get("aqui"));
    }

    @Test
    public void misspellingsAreNotWordsInAnyLanguageAndFixesAreCatalan() throws Exception {
        Set<String> ca = lines(new File("src/main/assets/dict_ca.txt"));
        Set<String> all = new HashSet<>();
        // Not Hungarian: a few of its words look the same ("esti", "mily"), and these fixes work only on
        // their own keyboard; the spell checker leaves such a word alone while Hungarian is on.
        File[] dicts = new File("src/main/assets").listFiles((d, n) -> n.startsWith("dict_") && !n.equals("dict_hu.txt"));
        for (File f : dicts) for (String w : lines(f)) all.add(w.toLowerCase());
        for (Map.Entry<String, String> e : CatalanTypos.all().entrySet()) {
            assertEquals(PredictionEngine.fold(e.getKey()), e.getKey());
            assertTrue(e.getKey(), e.getKey().length() >= 3);
            assertFalse(e.getKey() + " is a word in a dictionary", all.contains(e.getKey()));
            assertTrue(e.getValue() + " is not in the Catalan list", ca.contains(e.getValue()));
            assertEquals(e.getKey(), PredictionEngine.stripCatalanLetters(e.getValue()));
        }
    }

    @Test
    public void keySlipsAreNotWordsAndFixesAreCatalan() throws Exception {
        Set<String> ca = lines(new File("src/main/assets/dict_ca.txt"));
        Set<String> all = new HashSet<>();
        File[] dicts = new File("src/main/assets").listFiles((d, n) -> n.startsWith("dict_"));
        for (File f : dicts) for (String w : lines(f)) all.add(w.toLowerCase());
        try (BufferedReader r = new BufferedReader(new InputStreamReader(
                new FileInputStream("src/main/assets/keytypos_ca.txt"), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                String[] p = line.split("\t");
                assertEquals(line, 2, p.length);
                assertFalse(line, all.contains(p[0]));
                assertTrue(line, ca.contains(p[1]));
                assertEquals(line, p[0].charAt(0), p[1].charAt(0));
            }
        }
    }
}
