package com.bbgboard.keyboard;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class AccentExceptionsTest {

    @Test
    public void knownRealWordsAreProtected() {
        assertTrue(AccentExceptions.isRealSpanish("acabare"));
        assertTrue(AccentExceptions.isRealFrench("abonne"));
        assertFalse(AccentExceptions.isRealSpanish("despues"));
        assertFalse(AccentExceptions.isRealFrench("garcon"));
    }

    @Test
    public void entriesAreLowercaseWithoutAccents() {
        String accents = "áàâäãéèêëíìîïóòôöõúùûüçÿ";
        for (java.util.Set<String> set : java.util.Arrays.asList(AccentExceptions.spanish(), AccentExceptions.french())) {
            assertTrue(set.size() > 100);
            for (String w : set) {
                assertTrue(w, w.equals(w.toLowerCase(java.util.Locale.ROOT)));
                for (int i = 0; i < w.length(); i++) assertTrue(w, accents.indexOf(w.charAt(i)) < 0);
            }
        }
    }
}
