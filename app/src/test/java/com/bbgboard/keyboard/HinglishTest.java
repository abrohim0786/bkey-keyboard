package com.bbgboard.keyboard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.service.textservice.SpellCheckerService;
import android.view.textservice.SuggestionsInfo;
import android.view.textservice.TextInfo;

import java.io.File;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/** Hinglish: its word list, corrections, spell checker, and typing it together with English. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class HinglishTest {

    private static final String HIN = KeyboardPreferences.LANG_HI_LATN, EN = KeyboardPreferences.LANG_EN;

    private static List<String> words(String asset) throws Exception {
        return Files.readAllLines(new File("src/main/assets/" + asset).toPath(), StandardCharsets.UTF_8);
    }

    private static PredictionEngine engine(String active, String partner, String... on) {
        Context ctx = RuntimeEnvironment.getApplication();
        KeyboardPreferences prefs = new KeyboardPreferences(ctx);
        prefs.setEnabledLanguages(Arrays.asList(on));
        PredictionEngine e = new PredictionEngine(ctx, prefs);
        e.setActiveLatinLanguage(active);
        e.setPartnerLanguage(partner);
        return e;
    }

    private static List<String> typing(PredictionEngine e, String start) {
        return e.getThreeSuggestions(start, "", "", false);
    }

    private static List<String> after(PredictionEngine e, String before, String word) {
        return e.getThreeSuggestions("", word, before, false);
    }

    @Test
    public void theListIsClean() throws Exception {
        List<String> main = words("dict_hi_latn.txt"), extra = words("extra_hi_latn.txt");
        assertEquals("no word twice", main.size(), new HashSet<>(main).size());
        assertTrue(Collections.disjoint(main, extra));
        for (List<String> list : Arrays.asList(main, extra)) {
            for (String w : list) {
                assertTrue(w, w.matches("[a-z]{2,20}"));
                assertFalse(w, w.matches(".*(.)\\1\\1.*"));
            }
        }
        // No names of people, no English words, nothing crude.
        for (String w : new String[]{"rahul", "priya", "mohan", "arjun", "ankit", "gandhi", "company", "police",
                "doctor", "team", "steshan", "chodo", "randi", "balatkar"}) {
            assertFalse(w, main.contains(w));
        }
        for (String w : new String[]{"nahi", "kya", "theek", "yaar", "accha", "zindagi", "mohabbat", "chahiye"}) {
            assertTrue(w, main.contains(w));
        }
    }

    @Test
    public void suggestsHinglishAndNothingFromEnglishOnItsOwn() throws Exception {
        PredictionEngine e = engine(HIN, null, HIN, EN);
        assertTrue(typing(e, "nah").contains("nahi"));
        assertTrue(typing(e, "zar").contains("zaroorat"));
        Set<String> own = new HashSet<>(words("dict_hi_latn.txt"));
        for (char c = 'a'; c <= 'z'; c++) {
            for (char d = 'a'; d <= 'z'; d++) {
                String start = "" + c + d;
                for (String w : typing(e, start)) {
                    assertTrue(start + ": " + w, w.isEmpty() || w.equalsIgnoreCase(start) || own.contains(w.toLowerCase()));
                }
            }
        }
    }

    @Test
    public void englishAloneNeverSuggestsHinglish() throws Exception {
        PredictionEngine e = engine(EN, null, HIN, EN);
        Set<String> english = new HashSet<>();
        for (String w : words("dict_en.txt")) english.add(w.toLowerCase());
        for (String w : words("dict_hi_latn.txt").subList(0, 1500)) {
            if (english.contains(w) || w.length() < 3) continue;
            for (String s : typing(e, w.substring(0, w.length() - 1))) {
                assertFalse(w, s.equals(w));
            }
        }
        assertFalse(after(e, "", "kaise").contains("ho"));
    }

    @Test
    public void bothTogetherSuggestBoth() {
        for (String active : new String[]{HIN, EN}) {
            PredictionEngine e = engine(active, active.equals(HIN) ? EN : HIN, HIN, EN);
            List<String> bar = typing(e, "acc");
            assertTrue(active + bar, bar.contains("accha") && bar.contains("account"));
        }
    }

    @Test
    public void nextWordsFollowTheLanguageOfTheSentence() {
        for (String active : new String[]{HIN, EN}) {
            PredictionEngine e = engine(active, active.equals(HIN) ? EN : HIN, HIN, EN);
            assertTrue(active, after(e, "", "kaise").contains("ho"));
            assertTrue(active, after(e, "", "good").contains("morning"));
            assertFalse(active, after(e, "", "good").contains("hai"));
            // "do" is a word of both: the word before it decides.
            assertFalse(active, after(e, "mujhe", "do").contains("you"));
            assertTrue(active, after(e, "should", "do").contains("it"));
        }
    }

    @Test
    public void noSpellingInTheListsIsEverChanged() throws Exception {
        for (String pair : new String[]{null, EN}) {
            PredictionEngine e = engine(HIN, pair, HIN, EN);
            for (String asset : new String[]{"dict_hi_latn.txt", "extra_hi_latn.txt"}) {
                for (String w : words(asset)) assertNull(w, e.findAutoCorrection(w, false, false));
            }
        }
        // The same on the English keyboard once the two are paired.
        PredictionEngine e = engine(EN, HIN, HIN, EN);
        for (String asset : new String[]{"dict_hi_latn.txt", "extra_hi_latn.txt"}) {
            for (String w : words(asset)) assertNull(w, e.findAutoCorrection(w, false, false));
        }
    }

    @Test
    public void onlyPlainSlipsAreFixed() {
        PredictionEngine e = engine(HIN, null, HIN, EN);
        assertEquals("mujhe", e.findAutoCorrection("muuhe", false, false));
        for (String w : new String[]{"nhi", "kyu", "krna", "matlb", "school", "meeting", "recieve", "teh", "bohottt"}) {
            assertNull(w, e.findAutoCorrection(w, false, false));
        }
        // English is still corrected on the English keyboard with Hinglish as its second language.
        PredictionEngine en = engine(EN, HIN, HIN, EN);
        assertEquals("receive", en.findAutoCorrection("recieve", false, false));
        assertEquals("because", en.findAutoCorrection("becuase", false, false));
    }

    @Test
    public void aLearnedWordStaysInItsLanguage() {
        PredictionEngine e = engine(HIN, null, HIN, EN);
        for (int i = 0; i < 4; i++) e.learnWordAndTransition("chaltahai", "sab", false);
        assertTrue(typing(e, "chaltah").contains("chaltahai"));
        e.setActiveLatinLanguage(EN);
        assertFalse(typing(e, "chaltah").contains("chaltahai"));
    }

    private static Set<String> marked(List<String> all, String... langs) throws Exception {
        Context ctx = RuntimeEnvironment.getApplication();
        new KeyboardPreferences(ctx).setEnabledLanguages(Arrays.asList(langs));
        BkeySpellCheckerService service = Robolectric.buildService(BkeySpellCheckerService.class).create().get();
        SpellCheckerService.Session s = service.createSession();
        s.onCreate();
        Field lists = BkeySpellCheckerService.class.getDeclaredField("lists");
        lists.setAccessible(true);
        for (int i = 0; i < 600 && lists.get(null) == null; i++) Thread.sleep(50);
        Set<String> out = new HashSet<>();
        for (String w : all) {
            int a = s.onGetSuggestions(new TextInfo(w), 3).getSuggestionsAttributes();
            if ((a & SuggestionsInfo.RESULT_ATTR_LOOKS_LIKE_TYPO) != 0) out.add(w);
        }
        return out;
    }

    @Test
    public void theSpellCheckerNeverMarksHinglish() throws Exception {
        List<String> all = new java.util.ArrayList<>(words("dict_hi_latn.txt"));
        all.addAll(words("extra_hi_latn.txt"));
        assertEquals(Collections.emptySet(), marked(all, HIN));
        assertEquals(Collections.emptySet(), marked(all, HIN, EN));
        // A plain slip is marked, and so is an English mistake while English is on.
        assertEquals(new HashSet<>(Arrays.asList("muuhe", "wondow", "recieve")),
                marked(Arrays.asList("muuhe", "wondow", "recieve", "window", "mujhe"), HIN, EN));
    }

    /** The word as the keyboard sees it: every letter touched in the middle of its key. */
    private static TapProximity touched(String word) {
        String[] rows = {"qwertyuiop", "asdfghjkl", "zxcvbnm"};
        float[] left = {0, 50, 150};
        List<List<BlackBerryKeyboardView.KeyDef>> keys = new java.util.ArrayList<>();
        java.util.Map<Character, float[]> middle = new java.util.HashMap<>();
        for (int r = 0; r < 3; r++) {
            List<BlackBerryKeyboardView.KeyDef> row = new java.util.ArrayList<>();
            for (int i = 0; i < rows[r].length(); i++) {
                BlackBerryKeyboardView.KeyDef k = new BlackBerryKeyboardView.KeyDef(rows[r].substring(i, i + 1), "",
                        Collections.<String>emptyList(), BlackBerryKeyboardView.KeyType.CHAR, 1f);
                float x = left[r] + i * 100, y = r * 150;
                k.rect.set(x + 5, y + 10, x + 95, y + 140);
                row.add(k);
                middle.put(rows[r].charAt(i), new float[]{x + 50, y + 75});
            }
            keys.add(row);
        }
        TapProximity.Trace trace = new TapProximity.Trace();
        for (char c : word.toCharArray()) trace.add("" + c, middle.get(c));
        return trace.snapshot(word, TapProximity.Keys.of(keys));
    }

    private static String corrected(PredictionEngine e, String word) {
        return e.findAutoCorrection(word, false, false, touched(word));
    }

    @Test
    public void aSlipGoesToTheWordOfEitherLanguage() {
        PredictionEngine both = engine(EN, HIN, HIN, EN);
        // Hinglish slips are never turned into an English word that only happens to be near.
        assertEquals("nahi", corrected(both, "nahu"));
        assertEquals("kitne", corrected(both, "kitje"));
        // English slips still become English.
        assertEquals("where", corrected(both, "whete"));
        assertEquals("morning", corrected(both, "mornimg"));
        for (String w : new String[]{"karu", "chaloge", "yaar", "meeting", "please", "bhej", "haan"}) assertNull(w, corrected(both, w));
        // Without the pair the English keyboard knows only English.
        PredictionEngine alone = engine(EN, null, HIN, EN);
        assertFalse("nahi".equals(corrected(alone, "nahu")));
    }

    @Test
    public void capitalsAreKept() {
        PredictionEngine e = engine(HIN, EN, HIN, EN);
        assertNull(e.findAutoCorrection("Yaar", false, false));
        assertNull(e.findAutoCorrection("Meeting", false, false));
        assertEquals("Mujhe", e.findAutoCorrection("Muuhe", false, false));
    }

    @Test
    public void turningThePairOffSeparatesThemAtOnce() {
        PredictionEngine e = engine(HIN, EN, HIN, EN);
        assertTrue(typing(e, "acc").contains("account"));
        e.setPartnerLanguage(null);
        assertFalse(typing(e, "acc").contains("account"));
        assertFalse(after(e, "", "good").contains("morning"));
    }

    @Test
    public void aThirdLanguageStaysOut() {
        // Spanish and Hindi are on too, but not in the pair.
        PredictionEngine e = engine(HIN, EN, HIN, EN, KeyboardPreferences.LANG_ES, KeyboardPreferences.LANG_HI);
        for (String start : new String[]{"grac", "hol", "mañ", "nah", "acc"}) {
            for (String w : typing(e, start)) {
                assertFalse(start + " " + w, w.equals("gracias") || w.equals("hola") || w.equals("mañana"));
                assertTrue(start + " " + w, w.matches("[\\p{IsLatin}'’ .-]*"));
            }
        }
        e.setActiveLatinLanguage(KeyboardPreferences.LANG_ES);
        assertTrue(typing(e, "grac").contains("gracias"));
        assertFalse(typing(e, "nah").contains("nahi"));
    }
}
