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

public class PolishTyposTest {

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

    private static Set<String> dictionary(String lang) throws Exception {
        return lines(new File("src/main/assets/dict_" + lang + ".txt"));
    }

    @Test
    public void fixesKnownMisspellings() {
        assertEquals("w ogóle", PolishTypos.get("wogóle"));
        assertEquals("na pewno", PolishTypos.get("napewno"));
        assertEquals("poszedłem", PolishTypos.get("poszłem"));
        assertEquals("który", PolishTypos.get("ktury"));
        assertEquals("już", PolishTypos.get("juz"));
        assertEquals("będę", PolishTypos.get("bede"));
        assertEquals("dziękuję", PolishTypos.get("dziekuje"));
        assertNull(PolishTypos.get("już"));
        // Real words are never changed, even when they look like a word without its Polish letters.
        assertNull(PolishTypos.get("laska"));
        assertNull(PolishTypos.get("bez"));
        assertNull(PolishTypos.get("napisze"));
    }

    @Test
    public void keysAreFoldedLongEnoughAndChangeTheWord() {
        for (Map.Entry<String, String> e : PolishTypos.all().entrySet()) {
            assertEquals(PredictionEngine.fold(e.getKey()), e.getKey());
            assertTrue(e.getKey(), e.getKey().length() >= 3);
            assertFalse(e.getKey().equals(e.getValue()));
        }
    }

    @Test
    public void misspellingsAreNotWordsInAnyLanguageAndFixesArePolish() throws Exception {
        Set<String> pl = dictionary("pl");
        Set<String> all = new HashSet<>();
        // Not Hungarian: a few of its words look the same ("esti", "mily"), and these fixes work only on
        // their own keyboard; the spell checker leaves such a word alone while Hungarian is on.
        File[] dicts = new File("src/main/assets").listFiles((d, n) -> n.startsWith("dict_") && !n.equals("dict_hu.txt"));
        for (File f : dicts) for (String w : lines(f)) all.add(w.toLowerCase());
        for (Map.Entry<String, String> e : PolishTypos.all().entrySet()) {
            assertFalse(e.getKey() + " is a word in a dictionary", all.contains(e.getKey()));
            for (String part : e.getValue().split(" ")) {
                assertTrue(part + " is not in the Polish list", pl.contains(part) || pl.contains(
                        Character.toUpperCase(part.charAt(0)) + part.substring(1)));
            }
        }
    }

    @Test
    public void otherLanguagesNeverUsePolishLetters() throws Exception {
        // Polish letters stay Polish: no other word list has them, so their suggestions and
        // corrections can't change.
        File[] dicts = new File("src/main/assets").listFiles((d, n) -> n.startsWith("dict_") && !n.equals("dict_pl.txt"));
        for (File f : dicts) {
            for (String w : lines(f)) {
                for (char c : "ąćęłńśźżĄĆĘŁŃŚŹŻ".toCharArray()) {
                    assertTrue(f.getName() + ": " + w, w.indexOf(c) < 0);
                }
            }
        }
    }

    @Test
    public void polishLettersAreStrippedForTheBareIndex() {
        assertEquals("zolty", PredictionEngine.stripPolishLetters("żółty"));
        assertEquals("zrodlo", PredictionEngine.stripPolishLetters("źródło"));
        assertEquals("cma", PredictionEngine.stripPolishLetters("ćma"));
        assertEquals("pies", PredictionEngine.stripPolishLetters("pies"));
        // Other languages' accents are left to their own stripping.
        assertEquals("città", PredictionEngine.stripPolishLetters("città"));
    }
}
