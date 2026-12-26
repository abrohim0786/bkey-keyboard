package com.bbgboard.keyboard;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.Test;

public class SpellNearTest {

    private static Map<String, Integer> rank(String... words) {
        Map<String, Integer> m = new HashMap<>();
        for (int i = 0; i < words.length; i++) m.put(words[i], i);
        return m;
    }

    @Test
    public void theCloseWordIsNotTheFix() {
        Map<String, Integer> r = rank("receive", "relieve", "recite");
        String abc = SpellNear.alphabetOf(r.keySet());
        assertEquals("relieve", SpellNear.nearWord("recieve", "receive", r, abc));
    }

    @Test
    public void theMostCommonCloseWordWins() {
        Map<String, Integer> r = rank("than", "then", "thin", "that");
        String abc = SpellNear.alphabetOf(r.keySet());
        // "thna": swap gives "than" (the fix); of the others one edit away none exist, so nothing.
        assertNull(SpellNear.nearWord("thna", "than", r, abc));
        // "thwn": "then" and "than" are both one change away; the fix is "then", so "than".
        assertEquals("than", SpellNear.nearWord("thwn", "then", r, abc));
    }

    @Test
    public void aSlipOntoTheNextKeyBeatsAMoreCommonFarLetter() {
        // "fpr": "far" (p for a, far apart) is more common here than "for" (p next to o).
        Map<String, Integer> r = rank("far", "for");
        assertEquals("for", SpellNear.nearWordOnKeys("fpr", r, SpellNear.alphabetOf(r.keySet())));
        // Letters that sound alike are not far: "grasias" -> "gracias".
        assertEquals(false, SpellNear.farChange("grasias", "gracias"));
        assertEquals(true, SpellNear.farChange("ehat", "that"));
    }

    @Test
    public void severalChoicesBestFirst() {
        // "tean": "tea" (a letter added) first; "team" (n next to m) before the more common
        // "than" (h far from e); "mean" is a fourth and left out.
        Map<String, Integer> r = rank("tea", "than", "team", "mean");
        java.util.List<String> c = SpellNear.nearWords("tean", r, SpellNear.alphabetOf(r.keySet()), true, 3);
        assertEquals(java.util.Arrays.asList("tea", "team", "than"), c);
        assertEquals("tea", SpellNear.nearWordOnKeys("tean", r, SpellNear.alphabetOf(r.keySet())));
        assertEquals(0, SpellNear.nearWords("ab", r, "ab", true, 3).size());
    }

    @Test
    public void twoCommonWordsWithoutTheSpace() {
        Map<String, Integer> r = rank("the", "is", "this", "a", "lot", "thesis");
        assertArrayEquals(new String[]{"this", "is"}, SpellNear.missingSpace("thisis", r, 2000, true));
        assertArrayEquals(new String[]{"a", "lot"}, SpellNear.missingSpace("alot", r, 2000, true));
        assertNull(SpellNear.missingSpace("alot", r, 2000, false));      // one letter only in English
        assertNull(SpellNear.missingSpace("thisis", r, 2, true));        // "this", "is" not common enough
    }

    @Test
    public void shortOrEmptyGivesNothing() {
        Map<String, Integer> r = rank("an", "as");
        assertNull(SpellNear.nearWord("ab", "an", r, "ans"));
        assertNull(SpellNear.nearWord("abc", "abd", new HashMap<>(), "abc"));
        assertNull(SpellNear.nearWord(null, "x", r, "a"));
    }

    @Test
    public void aWordTypedTwiceIsFound() {
        List<int[]> r = SpellNear.repeats("I saw the the cat");
        assertEquals(1, r.size());
        assertArrayEquals(new int[]{6, 13}, r.get(0));
        assertEquals(1, SpellNear.repeats("The the end").size());
        assertEquals(1, SpellNear.repeats("это это").size());
    }

    @Test
    public void repeatsSaidOnPurposeAreLeftAlone() {
        for (String t : Arrays.asList("very very good", "bye bye", "no no no", "he had had enough",
                "that that is", "ha ha", "the, the", "the\nthe", "a a", "في في", "धीरे धीरे", "the  thenext")) {
            assertTrue(t, SpellNear.repeats(t).isEmpty());
        }
    }

    @Test
    public void threeInARowIsMarkedOnce() {
        assertEquals(1, SpellNear.repeats("the the the").size());
    }
}
