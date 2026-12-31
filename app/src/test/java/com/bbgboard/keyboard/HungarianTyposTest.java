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

public class HungarianTyposTest {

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
    public void fixesCommonMisspellings() {
        String[][] cases = {{"muszály", "muszáj"}, {"mindíg", "mindig"}, {"kissebb", "kisebb"}, {"elsö", "első"},
                {"igy", "így"}, {"mégegyszer", "még egyszer"}, {"koszonom", "köszönöm"}, {"miert", "miért"}};
        for (String[] c : cases) assertEquals(c[0], c[1], HungarianTypos.get(c[0]));
        assertNull(HungarianTypos.get("köszönöm"));
        // Words that are real without their marks are never changed.
        for (String w : new String[]{"mar", "meg", "kor", "fel", "en", "is", "ezer", "ok"}) assertNull(w, HungarianTypos.get(w));
    }

    @Test
    public void misspellingsAreNotWordsInAnyLanguageAndFixesAreHungarian() throws Exception {
        Set<String> hu = lines(new File("src/main/assets/dict_hu.txt"));
        Set<String> all = new HashSet<>();
        File[] dicts = new File("src/main/assets").listFiles((d, n) -> n.startsWith("dict_") && !n.equals("dict_en_in.txt"));
        for (File f : dicts) for (String w : lines(f)) all.add(w.toLowerCase());
        for (Map.Entry<String, String> e : HungarianTypos.all().entrySet()) {
            assertTrue(e.getKey(), e.getKey().length() >= 3);
            assertFalse(e.getKey() + " is a word in a dictionary", all.contains(e.getKey()));
            for (String part : e.getValue().split(" ")) {
                assertTrue(part + " is not in the Hungarian list", hu.contains(part));
            }
        }
    }

    @Test
    public void keySlipsAreNotWordsAndFixesAreHungarian() throws Exception {
        Set<String> hu = lines(new File("src/main/assets/dict_hu.txt"));
        Set<String> all = new HashSet<>();
        File[] dicts = new File("src/main/assets").listFiles((d, n) -> n.startsWith("dict_") && !n.equals("dict_en_in.txt"));
        for (File f : dicts) for (String w : lines(f)) all.add(w.toLowerCase());
        try (BufferedReader r = new BufferedReader(new InputStreamReader(
                new FileInputStream("src/main/assets/keytypos_hu.txt"), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                String[] p = line.split("\t");
                assertEquals(line, 2, p.length);
                assertFalse(line, all.contains(p[0]));
                assertTrue(line, hu.contains(p[1]));
                assertEquals(line, p[0].charAt(0), p[1].charAt(0));
            }
        }
    }
}
