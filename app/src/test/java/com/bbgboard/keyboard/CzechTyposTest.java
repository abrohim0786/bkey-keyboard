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

public class CzechTyposTest {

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
        assertEquals("děkuji", CzechTypos.get("dekuji"));
        assertEquals("protože", CzechTypos.get("protoze"));
        assertEquals("nevím", CzechTypos.get("nevim"));
        assertNull(CzechTypos.get("děkuji"));
        // Real words of their own are never changed.
        assertNull(CzechTypos.get("byt"));
        assertNull(CzechTypos.get("pes"));
        assertNull(CzechTypos.get("auto"));
        assertNull(CzechTypos.get("tady"));
    }

    @Test
    public void misspellingsAreNotWordsInAnyLanguageAndFixesAreCzech() throws Exception {
        Set<String> cs = lines(new File("src/main/assets/dict_cs.txt"));
        Set<String> all = new HashSet<>();
        File[] dicts = new File("src/main/assets").listFiles((d, n) -> n.startsWith("dict_"));
        for (File f : dicts) for (String w : lines(f)) all.add(w.toLowerCase());
        for (Map.Entry<String, String> e : CzechTypos.all().entrySet()) {
            assertEquals(PredictionEngine.fold(e.getKey()), e.getKey());
            assertTrue(e.getKey(), e.getKey().length() >= 3);
            assertFalse(e.getKey() + " is a word in a dictionary", all.contains(e.getKey()));
            assertTrue(e.getValue() + " is not in the Czech list", cs.contains(e.getValue()));
            assertEquals(e.getKey(), PredictionEngine.stripCzechLetters(e.getValue()));
        }
    }

    @Test
    public void keySlipsAreNotWordsAndFixesAreCzech() throws Exception {
        Set<String> cs = lines(new File("src/main/assets/dict_cs.txt"));
        Set<String> all = new HashSet<>();
        File[] dicts = new File("src/main/assets").listFiles((d, n) -> n.startsWith("dict_"));
        for (File f : dicts) for (String w : lines(f)) all.add(w.toLowerCase());
        try (BufferedReader r = new BufferedReader(new InputStreamReader(
                new FileInputStream("src/main/assets/keytypos_cs.txt"), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                String[] p = line.split("\t");
                assertEquals(line, 2, p.length);
                assertFalse(line, all.contains(p[0]));
                assertTrue(line, cs.contains(p[1]));
                assertEquals(line, p[0].charAt(0), p[1].charAt(0));
            }
        }
    }
}
