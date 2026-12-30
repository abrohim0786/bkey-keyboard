package com.bbgboard.keyboard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import java.util.Arrays;
import java.util.List;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/** A saved email address: at the side while what is typed is a word, in the middle otherwise. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class EmailPlaceTest {

    private PredictionEngine engine(String... emails) throws Exception {
        Context ctx = RuntimeEnvironment.getApplication();
        KeyboardPreferences prefs = new KeyboardPreferences(ctx);
        prefs.setEnabledLanguages(Arrays.asList("en", "fr"));
        PredictionEngine e = new PredictionEngine(ctx, prefs);
        e.setActiveLatinLanguage("en");
        for (int i = 0; i < 600 && !e.getThreeSuggestions("hel", "", "", false).contains("hello"); i++) Thread.sleep(20);
        for (String mail : emails) {
            for (int i = 0; i < 100 && !e.learnWordAndTransition(mail, "", "", false, true, true); i++) Thread.sleep(10);
        }
        return e;
    }

    private static void check(PredictionEngine e, String typed, String mail, boolean middle) {
        List<String> bar = e.getThreeSuggestions(typed, "", "", false);
        assertTrue(typed + " " + bar, bar.contains(mail));
        assertEquals(typed + " " + bar, middle, bar.get(1).equals(mail));
        if (!middle) assertFalse(typed + " " + bar, bar.get(1).isEmpty() || bar.get(1).indexOf('@') >= 0);
    }

    @Test
    public void aWordKeepsTheMiddleAndTheAddressTakesItAfter() throws Exception {
        PredictionEngine e = engine("goodman77@hotmail.com", "snooptiger4@gmail.com");
        for (boolean both : new boolean[]{false, true}) {
            e.setPartnerLanguage(both ? "fr" : null);
            check(e, "snoop", "snooptiger4@gmail.com", false);
            check(e, "Snoop", "snooptiger4@gmail.com", false);
            check(e, "goodm", "goodman77@hotmail.com", true);
            check(e, "goodman7", "goodman77@hotmail.com", true);
            check(e, "snoopt", "snooptiger4@gmail.com", true);
        }
        e.setPartnerLanguage(null);
        e.setEmailField(true);
        check(e, "snoop", "snooptiger4@gmail.com", true);
    }

    @Test
    public void anAddressWaitsForFiveLetters() throws Exception {
        PredictionEngine e = engine("goodman77@hotmail.com", "snooptiger4@gmail.com", "ab@mail.com");
        for (boolean field : new boolean[]{false, true}) {
            e.setEmailField(field);
            for (String typed : new String[]{"s", "sn", "sno", "snoo", "goo", "good", "Good", "ab@", "ab@m"}) {
                String bar = e.getThreeSuggestions(typed, "", "", false).toString();
                assertFalse(typed + " " + bar, bar.contains("@") && bar.contains(".com"));
            }
            check(e, "ab@ma", "ab@mail.com", true);
        }
    }

    @Test
    public void twoAddressesThatStartAlike() throws Exception {
        PredictionEngine e = engine("snooptiger4@hotmail.com", "snooptiger4@gmail.com");
        List<String> bar = e.getThreeSuggestions("snoop", "", "", false);
        assertTrue(bar + "", bar.get(1).indexOf('@') < 0 && (bar.get(0) + bar.get(2)).indexOf('@') > 0);
        bar = e.getThreeSuggestions("snoopt", "", "", false);
        assertTrue(bar + "", bar.get(1).indexOf('@') > 0);
    }
}
