package com.bbgboard.keyboard;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Collections;
import java.util.Locale;
import java.util.function.Function;

import org.junit.Test;

public class KeyWordOverlayTest {

    private static final Function<String, String> FOLD = l -> l.toLowerCase(Locale.ROOT);
    // Accents fold to the plain letter, as on the keyboard (é sits on the e key).
    private static final Function<String, String> FOLD_ACCENTS =
            l -> PredictionEngine.stripCzechLetters(l.toLowerCase(Locale.ROOT));

    @Test
    public void eachWordGoesOnItsNextLetter() {
        assertArrayEquals(new String[]{"l", "r", "a"},
                KeyWordOverlay.place(Arrays.asList("hello", "here", "head"), "he", FOLD));
    }

    @Test
    public void nextWordsGoOnTheirFirstLetter() {
        assertArrayEquals(new String[]{"t", "a", "y"},
                KeyWordOverlay.place(Arrays.asList("the", "a", "you"), "", FOLD));
    }

    @Test
    public void twoWordsNeverShareAKey() {
        // hello, hell and help all continue with l: only the first one gets the key.
        assertArrayEquals(new String[]{"l", null, null},
                KeyWordOverlay.place(Arrays.asList("hello", "hell", "help"), "he", FOLD));
    }

    @Test
    public void typedWordItselfAndNonCompletionsGetNoKey() {
        // "he" is the word typed (no next letter); "she" does not continue "he".
        assertArrayEquals(new String[]{null, null, "a"},
                KeyWordOverlay.place(Arrays.asList("he", "she", "heart"), "he", FOLD));
    }

    @Test
    public void capitalsAndAccentsMatchTheirKeys() {
        assertArrayEquals(new String[]{"e"},
                KeyWordOverlay.place(Collections.singletonList("Děkuji"), "D", FOLD_ACCENTS));
        assertArrayEquals(new String[]{"k"},
                KeyWordOverlay.place(Collections.singletonList("děkuji"), "de", FOLD_ACCENTS));
    }

    @Test
    public void emptyPhrasesAndOddInputAreSkipped() {
        assertArrayEquals(new String[]{null, null, null},
                KeyWordOverlay.place(Arrays.asList("", null, "na shledanou"), "", FOLD));
        assertArrayEquals(new String[]{null},
                KeyWordOverlay.place(Collections.singletonList("it's"), "it", FOLD));
        assertEquals(0, KeyWordOverlay.place(null, "x", FOLD).length);
        assertNull(KeyWordOverlay.place(Collections.singletonList("a"), "abc", FOLD)[0]);
    }

    @Test
    public void arabicWordsGoOnTheirNextLetter() {
        assertArrayEquals(new String[]{"ر", "ك"},
                KeyWordOverlay.place(Arrays.asList("مرحبا", "مكان"), "م", FOLD));
    }

    /** The words are drawn over the picture of the keys and are not part of what makes it redraw. */
    @Test
    public void wordsNeverMakeTheKeysRedraw() throws Exception {
        String src = new String(Files.readAllBytes(Paths.get(
                "src/main/java/com/bbgboard/keyboard/BlackBerryKeyboardView.java")), StandardCharsets.UTF_8);
        int s = src.indexOf("private long keyLayerSignature()");
        int e = src.indexOf("private boolean ensureKeyLayer(", s);
        assertTrue(s > 0 && e > s);
        String sig = src.substring(s, e);
        assertFalse("the key picture must not depend on the words", sig.contains("keyWords"));
        int d = src.indexOf("private void drawKeyRowsDirect(");
        int d2 = src.indexOf("private void drawFretLines(", d);
        assertFalse("the words are not drawn into the key picture", src.substring(d, d2).contains("drawKeyWords"));
    }

    @Test
    public void aSharedLetterIsFilledByTheNextBestWord() {
        // Slots [second, best, third]: "that" (best) takes a; "than" shares it, so "this" fills in on i.
        String[] got = KeyWordOverlay.placeForKeys(
                Arrays.asList("the", "that", "than", "that", "this", "there"), 3, "th", FOLD);
        assertArrayEquals(new String[]{"e", "a", null, null, "i", null}, got);
    }

    @Test
    public void neverMoreThanThreeWords() {
        String[] got = KeyWordOverlay.placeForKeys(
                Arrays.asList("hello", "here", "head", "help", "heavy", "hero"), 3, "he", FOLD);
        int n = 0;
        for (String l : got) if (l != null) n++;
        assertEquals(3, n);
        assertArrayEquals(new String[]{"l", "r", "a", null, null, null}, got);
    }

    @Test
    public void theBestSlotWinsASharedLetter() {
        // "help" is the best (middle slot); "hello" shares l and gives way.
        String[] got = KeyWordOverlay.placeForKeys(
                Arrays.asList("hello", "help", "here"), 3, "he", FOLD);
        assertArrayEquals(new String[]{null, "l", "r"}, got);
    }

    @Test
    public void extrasNeverRepeatASlotWord() {
        // The typed word fills no key; "the" as an extra is already a slot.
        String[] got = KeyWordOverlay.placeForKeys(
                Arrays.asList("th", "the", "thy", "the", "this"), 3, "th", FOLD);
        assertArrayEquals(new String[]{null, "e", "y", null, "i"}, got);
    }

    @Test
    public void upToFiveWordsOnTheKeys() {
        String[] got = KeyWordOverlay.placeForKeys(
                java.util.Arrays.asList("so", "sil", "silence", "silicon", "silk", "silver", "silent", "sill"), 3, "sil", FOLD);
        int n = 0;
        for (String l : got) if (l != null) n++;
        assertEquals(KeyWordOverlay.MAX_WORDS, 5);
        assertTrue(n <= 5);
        assertEquals(5, n);   // e, i, k, v, l: "silent" shares e with "silence" and gives way
    }

    @Test
    public void wordsNeverGoOnNeighbouringKeys() {
        // Row "asdf...": a and s are neighbours, so "ask" (best) keeps a and "assist" waits.
        java.util.function.BiPredicate<String, String> nextTo = (x, y) -> {
            String row = "asdfghjkl";
            int i = row.indexOf(x), j = row.indexOf(y);
            return i >= 0 && j >= 0 && Math.abs(i - j) == 1;
        };
        // "sun" (best) takes s; "ant" (a) and "dog" (d) sit next to s, so they give way; "hat" fits.
        String[] got = KeyWordOverlay.placeForKeys(
                Arrays.asList("ant", "sun", "dog", "hat"), 3, "", FOLD, nextTo);
        assertArrayEquals(new String[]{null, "s", null, "h"}, got);
    }

    @Test
    public void typedPartColoursOnlyWhatWasTyped() {
        assertEquals(3, KeyWordOverlay.typedPart("hello", "hello", 3));
        assertEquals(0, KeyWordOverlay.typedPart("hello", "hello", 0));
        // A cut word ("intern…") never colours the "…".
        assertEquals(6, KeyWordOverlay.typedPart("intern\u2026", "international", 9));
        assertEquals(2, KeyWordOverlay.typedPart("\u0645\u0631\u062D\u0628\u0627", "\u0645\u0631\u062D\u0628\u0627", 2));
    }

    @Test
    public void typedPartDirection() {
        assertTrue(KeyWordOverlay.isRtl("\u0645\u0631\u062D\u0628\u0627"));
        assertFalse(KeyWordOverlay.isRtl("hello"));
        assertFalse(KeyWordOverlay.isRtl("\u0995\u09BF"));
        assertTrue(KeyWordOverlay.isDark(0xFF202124));    // light theme text
        assertFalse(KeyWordOverlay.isDark(0xFFFFFFFF));   // dark theme text
    }

    @Test
    public void clashSeesTheWordsTriedOnEachKey() {
        java.util.Map<String, String> wordOf = new java.util.HashMap<>();
        // Two long words clash; a short one fits beside anything.
        java.util.function.BiPredicate<String, String> clash = (a, b) ->
                wordOf.get(a).length() > 4 && wordOf.get(b).length() > 4;
        String[] out = KeyWordOverlay.placeForKeys(java.util.Arrays.asList("hello", "hippo", "hut"), 3, "h",
                s -> s.toLowerCase(java.util.Locale.ROOT), clash, wordOf);
        assertEquals(null, out[0]);   // "hello" would sit too close to "hippo"
        assertEquals("i", out[1]);    // the best word goes first
        assertEquals("u", out[2]);    // a short word fits
    }
}
