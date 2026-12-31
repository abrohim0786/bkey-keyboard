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
    public void spokenArabicIsNotMarkedAndTyposStillAre() throws Exception {
        SpellCheckerService.Session s = session(KeyboardPreferences.LANG_AR);
        for (String w : ("حبيب انا بكره باخذه اجازه اكدلي بتكون فيه عشان ابلغهم اني بيقول حتكون هتكون بتروح بتشوف "
                + "باكون تاكدلي ابغى شفتها وين ليش هذي وش جيبلي سويلي بيتصل بتجي ماعندي الحين").split(" ")) {
            assertEquals(w, false, marked(s.onGetSuggestions(new TextInfo(w), 3)));
        }
        for (String w : "المدرشة السيارت الجامغة المستشقى الحكونة الرياش المملطة".split(" ")) {
            assertEquals(w, true, marked(s.onGetSuggestions(new TextInfo(w), 3)));
        }
    }

    @Test
    public void spokenArabicNeedsACommonWordInside() throws Exception {
        java.util.Map<String, Integer> rank = new java.util.HashMap<>();
        rank.put("تكون", 19);
        rank.put("اكد", 300);
        rank.put("نادره", 30000);
        assertTrue(BkeySpellCheckerService.knownInSpokenArabic("بتكون", rank));
        assertTrue(BkeySpellCheckerService.knownInSpokenArabic("اكدلي", rank));
        assertEquals(false, BkeySpellCheckerService.knownInSpokenArabic("متكون", rank));
        assertEquals(false, BkeySpellCheckerService.knownInSpokenArabic("بنادره", rank));   // a rare word inside
        assertEquals(false, BkeySpellCheckerService.knownInSpokenArabic("بتكةن", rank));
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

    private static void learnedStore(String words, String pairs) {
        RuntimeEnvironment.getApplication().getSharedPreferences("bb_keyboard_learned_prefs", Context.MODE_PRIVATE)
                .edit().putString("words_v1", words).putString("bigrams_v1", pairs).commit();
        LearnedStore.of(RuntimeEnvironment.getApplication()).load();   // moves them to where they are kept now
        org.robolectric.shadows.ShadowLooper.idleMainLooper();
    }

    /** The word at the given place, checked inside its sentence as a text field does. */
    private static SuggestionsInfo inSentence(SpellCheckerService.Session s, String text, String word) throws Exception {
        // The phone gives the session its language through this object.
        java.lang.reflect.Constructor<?> c = null;
        for (java.lang.reflect.Constructor<?> k : Class.forName(
                "android.service.textservice.SpellCheckerService$InternalISpellCheckerSession").getDeclaredConstructors()) {
            if (Arrays.asList(k.getParameterTypes()).contains(SpellCheckerService.Session.class)) c = k;
        }
        c.setAccessible(true);
        Object[] args = new Object[c.getParameterCount()];
        for (int i = 0; i < args.length; i++) {
            Class<?> t = c.getParameterTypes()[i];
            args[i] = t == String.class ? "en" : t == int.class ? (Object) 0 : t == SpellCheckerService.Session.class ? s : null;
        }
        Field internal = SpellCheckerService.Session.class.getDeclaredField("mInternalSession");
        internal.setAccessible(true);
        internal.set(s, c.newInstance(args));
        android.view.textservice.SentenceSuggestionsInfo r = s.onGetSentenceSuggestionsMultiple(
                new TextInfo[]{new TextInfo(text, 1, 1)}, 3)[0];
        for (int j = 0; j < r.getSuggestionsCount(); j++) {
            if (r.getOffsetAt(j) == text.indexOf(word)) return r.getSuggestionsInfoAt(j);
        }
        throw new AssertionError(word + " was not checked");
    }

    @Test
    public void aMistakeTypedOnceIsStillMarked() throws Exception {
        learnedStore("{\"wondow\":1,\"recieve\":2,\"bkeyish\":1}", "{}");
        SpellCheckerService.Session s = session(KeyboardPreferences.LANG_EN);
        assertTrue(marked(s.onGetSuggestions(new TextInfo("wondow"), 3)));
        assertTrue(marked(s.onGetSuggestions(new TextInfo("recieve"), 3)));
    }

    @Test
    public void aWordTheUserKeepsTypingIsNotMarkedWithoutARestart() throws Exception {
        learnedStore("{}", "{}");
        SpellCheckerService.Session s = session(KeyboardPreferences.LANG_EN);
        assertTrue(marked(s.onGetSuggestions(new TextInfo("wondow"), 3)));
        learnedStore("{\"wondow\":3}", "{}");
        assertEquals(false, marked(s.onGetSuggestions(new TextInfo("wondow"), 3)));
        learnedStore("{}", "{}");   // the learned words were cleared
        assertTrue(marked(s.onGetSuggestions(new TextInfo("wondow"), 3)));
    }

    @Test
    public void aMistakeThatOpensTheSentenceIsMarked() throws Exception {
        SpellCheckerService.Session s = session(KeyboardPreferences.LANG_EN);
        assertEquals("Window", suggestions(inSentence(s, "Wondow is open", "Wondow"))[0]);
        assertEquals("Window", suggestions(inSentence(s, "Yes. Wondow is open", "Wondow"))[0]);
        // Inside the sentence a capital means a name; at its start common names are left alone.
        assertEquals(false, marked(inSentence(s, "the Wondow is open", "Wondow")));
        for (String name : new String[]{"Saud", "Fahad", "Omar", "Reem", "Priya", "Github"}) {
            assertEquals(name, false, marked(inSentence(s, name + " is here", name)));
        }
    }

    @Test
    public void aLongWordWithTwoMistakesIsMarked() throws Exception {
        SpellCheckerService.Session s = session(KeyboardPreferences.LANG_EN);
        assertArrayEquals(new String[]{"beautiful"}, suggestions(s.onGetSuggestions(new TextInfo("beatifull"), 3)));
        // Short words, and other endings of a word, are left alone.
        assertEquals(false, marked(s.onGetSuggestions(new TextInfo("wondwo"), 3)));
        assertEquals(null, SpellNear.twoEditsAway("reconnected", java.util.Collections.singletonMap('r',
                Arrays.asList("reconnects")), java.util.Collections.singletonMap("reconnects", 5)));
    }

    @Test
    public void theWordBeforeChoosesAmongCloseWords() throws Exception {
        learnedStore("{}", "{\"مدينة\":{\"الرياح\":4}}");
        SpellCheckerService.Session s = session(KeyboardPreferences.LANG_AR);
        // ض and ظ are written one for the other.
        assertEquals("الرياض", suggestions(inSentence(s, "في الرياظ", "الرياظ"))[0]);
        // After a word the user follows with another close one, that one comes first.
        assertEquals("الرياح", suggestions(inSentence(s, "مدينة الرياظ", "الرياظ"))[0]);
    }
}
