package com.bbgboard.keyboard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.Test;

public class MultilingualTest {

    private static final List<String> ON = Arrays.asList("ar", "en", "es", "cs", "ru");

    @Test
    public void onlyLatinLanguagesCanBePaired() {
        for (String c : new String[]{"en", "es", "fr", "de", "it", "pt", "pt_br", "nl", "pl", "ro", "cs", "ca", "sv", "hu", "sw", "id", "ms", "fil", "tr", "hi_latn"}) {
            assertTrue(c, Multilingual.isEligible(c));
        }
        for (String c : new String[]{"ar", "fa", "ur", "hi", "bn", "ru", "uk", null, ""}) {
            assertFalse(String.valueOf(c), Multilingual.isEligible(c));
        }
    }

    @Test
    public void partnerWorksBothWaysForThePairOnly() {
        assertEquals("es", Multilingual.partnerOf("en,es", "en", ON));
        assertEquals("en", Multilingual.partnerOf("en,es", "es", ON));
        // A third language is never part of it: two languages only.
        assertNull(Multilingual.partnerOf("en,es", "cs", ON));
        assertNull(Multilingual.partnerOf("en,es", "ar", ON));
    }

    @Test
    public void brokenOrUnsafePairsAreOff() {
        assertNull(Multilingual.partnerOf("", "en", ON));
        assertNull(Multilingual.partnerOf(null, "en", ON));
        assertNull(Multilingual.partnerOf("en", "en", ON));
        assertNull(Multilingual.partnerOf("en,en", "en", ON));
        assertNull(Multilingual.partnerOf("en,es,cs", "en", ON));
        // A non-Latin language in a stored pair is ignored.
        assertNull(Multilingual.partnerOf("en,ru", "en", ON));
        assertNull(Multilingual.partnerOf("ar,en", "ar", ON));
        // Turned off in settings: the pair stops working.
        assertNull(Multilingual.partnerOf("en,es", "en", Arrays.asList("en", "ar")));
        assertNull(Multilingual.partnerOf("en,es", "es", Arrays.asList("es")));
    }

    private static List<String> slots(String second, String best, String third) {
        return Arrays.asList(second, best, third);
    }

    @Test
    public void completionsOfBothComeFirstTakingTurns() {
        // Typing "gra": English keeps its best ("great"), the Spanish "gracias" comes next.
        List<String> m = Multilingual.mergeSlots(slots("grand", "great", "grab"),
                slots("grande", "gracias", "gran"), "gra", true, true);
        assertEquals(slots("gracias", "great", "grand"), m);
    }

    @Test
    public void secondLanguageNeverAddsACorrection() {
        // "teh": English corrects it to "the"; the second language's unrelated words stay out.
        List<String> m = Multilingual.mergeSlots(slots("ten", "the", "tea"),
                slots("", "té", "tener"), "teh", true, false);
        assertEquals(slots("ten", "the", "tea"), m);
    }

    @Test
    public void accentsStillCountAsTheSameStart() {
        List<String> m = Multilingual.mergeSlots(slots("", "estate", ""),
                slots("", "está", ""), "esta", true, true);
        assertEquals(slots("está", "estate", ""), m);
    }

    @Test
    public void activeListIsUntouchedWhenTheSecondAddsNothing() {
        List<String> a = slots("grand", "great", "grab");
        assertEquals(a, Multilingual.mergeSlots(a, slots("", "", ""), "gra", true, false));
        assertEquals(a, Multilingual.mergeSlots(a, slots("hola", "si", ""), "gra", true, true));
    }

    @Test
    public void sameWordInBothIsShownOnce() {
        List<String> m = Multilingual.mergeSlots(slots("", "hotel", ""),
                slots("", "Hotel", "hoteles"), "hot", true, true);
        assertEquals(slots("hoteles", "hotel", ""), m);
    }

    @Test
    public void nextWordComesFromTheLanguageOfThePreviousWord() {
        // After a Spanish word only Spanish knows: Spanish next words first.
        List<String> m = Multilingual.mergeSlots(slots("is", "the", "a"),
                slots("tal", "días", "noches"), "", false, true);
        assertEquals(slots("tal", "días", "noches"), m);
        // After an English word: English next words, nothing from Spanish.
        m = Multilingual.mergeSlots(slots("is", "the", "a"),
                slots("tal", "días", "noches"), "", true, false);
        assertEquals(slots("is", "the", "a"), m);
        // Known in both: the active language first.
        m = Multilingual.mergeSlots(slots("", "the", ""),
                slots("", "días", ""), "", true, true);
        assertEquals(slots("días", "the", ""), m);
    }

    @Test
    public void emptyAndOddListsAreSafe() {
        assertEquals(slots("", "", ""), Multilingual.mergeSlots(null, null, "x", false, false));
        assertEquals(slots("", "", ""), Multilingual.mergeSlots(Collections.<String>emptyList(),
                slots("", "", ""), "", false, false));
        assertEquals(slots("", "abc", ""), Multilingual.mergeSlots(slots("", "abc", ""),
                Arrays.asList("", null, ""), "a", true, true));
        // The result always has three slots.
        assertEquals(3, Multilingual.mergeSlots(slots("a1", "a0", "a2"), slots("b1", "b0", "b2"), "", true, true).size());
    }
}
