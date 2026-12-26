package com.bbgboard.keyboard;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.service.textservice.SpellCheckerService;
import android.view.textservice.SuggestionsInfo;
import android.view.textservice.TextInfo;

import java.lang.reflect.Field;
import java.util.Arrays;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/** bkey's spell checker as the phone uses it, with the real lists and dictionaries. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class SpellCheckerServiceTest {

    private SpellCheckerService.Session session(String... langs) throws Exception {
        Context ctx = RuntimeEnvironment.getApplication();
        new KeyboardPreferences(ctx).setEnabledLanguages(Arrays.asList(langs));
        BkeySpellCheckerService service = Robolectric.buildService(BkeySpellCheckerService.class).create().get();
        SpellCheckerService.Session s = service.createSession();
        s.onCreate();
        Field lists = BkeySpellCheckerService.class.getDeclaredField("lists");
        lists.setAccessible(true);
        for (int i = 0; i < 600 && lists.get(null) == null; i++) Thread.sleep(50);
        assertTrue("lists not loaded", lists.get(null) != null);
        return s;
    }

    private static boolean marked(SuggestionsInfo si) {
        return (si.getSuggestionsAttributes() & SuggestionsInfo.RESULT_ATTR_LOOKS_LIKE_TYPO) != 0;
    }

    private static String[] suggestions(SuggestionsInfo si) {
        String[] out = new String[si.getSuggestionsCount()];
        for (int i = 0; i < out.length; i++) out[i] = si.getSuggestionAt(i);
        return out;
    }

    @Test
    public void wordOneLetterFromACommonWordIsMarked() throws Exception {
        SpellCheckerService.Session s = session(KeyboardPreferences.LANG_EN);
        SuggestionsInfo si = s.onGetSuggestions(new TextInfo("wondow"), 3);
        assertTrue(marked(si));
        assertArrayEquals(new String[]{"window"}, suggestions(si));
    }

    @Test
    public void twoWordsWithoutTheSpaceAreMarked() throws Exception {
        SpellCheckerService.Session s = session(KeyboardPreferences.LANG_EN);
        SuggestionsInfo si = s.onGetSuggestions(new TextInfo("thisis"), 3);
        assertTrue(marked(si));
        // The split first, then other close words (at most three choices in all).
        assertEquals("this is", suggestions(si)[0]);
        assertTrue(suggestions(si).length <= 3);
    }

    @Test
    public void realWordsNamesAndLinksAreLeftAlone() throws Exception {
        SpellCheckerService.Session s = session(KeyboardPreferences.LANG_EN);
        for (String w : new String[]{"window", "Wondow", "WONDOW", "wondow2", "a@b.co", "qzxvqzxv", "ok"}) {
            assertEquals(w, false, marked(s.onGetSuggestions(new TextInfo(w), 3)));
        }
    }

    @Test
    public void aWordOfASecondLanguageIsNotMarked() throws Exception {
        // "ventana" is Spanish: with Spanish on too it is a real word.
        SpellCheckerService.Session s = session(KeyboardPreferences.LANG_EN, KeyboardPreferences.LANG_ES);
        assertEquals(false, marked(s.onGetSuggestions(new TextInfo("ventana"), 3)));
    }

    @Test
    public void arabicWrittenWithoutHamzaOrWithHaIsNotMarked() throws Exception {
        SpellCheckerService.Session s = session(KeyboardPreferences.LANG_AR);
        for (String w : new String[]{"انا", "مدرسه", "الى"}) {
            assertEquals(w, false, marked(s.onGetSuggestions(new TextInfo(w), 3)));   // انا، مدرسه، الى
        }
    }

    @Test
    public void arabicSlipIsMarked() throws Exception {
        SpellCheckerService.Session s = session(KeyboardPreferences.LANG_AR);
        SuggestionsInfo si = s.onGetSuggestions(new TextInfo("هنلك"), 3);   // هنلك
        assertTrue(marked(si));
        assertEquals("هناك", suggestions(si)[0]);                           // هناك, then other close words
        assertTrue(suggestions(si).length <= 3);
    }
}
