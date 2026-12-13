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
