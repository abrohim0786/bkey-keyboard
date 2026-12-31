package com.bbgboard.keyboard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/** Past 10,000 learned words the least typed go first, and among equals the ones typed longest ago. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class LearnedLimitTest {

    private static String word(int i) {
        StringBuilder sb = new StringBuilder("w");
        for (int k = 0; k < 4; k++, i /= 26) sb.append((char) ('a' + i % 26));
        return sb.toString();
    }

    @Test
    public void onlyTheUsersOwnSureWordsAreShown() throws Exception {
        Context ctx = RuntimeEnvironment.getApplication();
        JSONObject words = new JSONObject().put("oncewordx", 1).put("twicewordx", 2).put("oftenwordx", 7)
                .put("house", 40).put("هذا", 60).put("اجازه", 9).put("ناشي", 8).put("عشان", 5).put("شوي", 1);
        ctx.getSharedPreferences("bb_keyboard_learned_prefs", Context.MODE_PRIVATE).edit()
                .putString("words_v1", words.toString()).commit();
        KeyboardPreferences prefs = new KeyboardPreferences(ctx);
        prefs.setEnabledLanguages(Arrays.asList("en", "ar"));
        PredictionEngine e = new PredictionEngine(ctx, prefs);
        e.setActiveLatinLanguage("en");
        assertEquals(Arrays.asList("oftenwordx", "عشان", "twicewordx"), shown(e, "ناشي"));
        assertEquals(e.getLearnedEntries().size(), e.getLearnedWordCount());

        // A backup keeps how often everyday words are used, and leaves out what was typed once.
        JSONObject backup = e.exportBackup(), saved = backup.getJSONObject("words");
        assertEquals(60, saved.getInt("هذا"));
        assertEquals(7, saved.getInt("oftenwordx"));
        assertTrue(!saved.has("oncewordx") && !saved.has("شوي"));
        int before = e.getLearnedWordCount();
        e.clearAllLearnedData();
        assertEquals(0, e.getLearnedWordCount());
        assertEquals(before, e.importBackup(backup));
        assertEquals(before, e.getLearnedWordCount());

        e.learnFullSentence("oncewordx");
        e.learnFullSentence("oncewordx");   // typed twice: sure now
        e.flushPendingSaveBlocking();
        assertTrue(shown(e, "").contains("oncewordx"));
    }

    private static java.util.List<String> shown(PredictionEngine e, String but) {
        java.util.List<String> out = new java.util.ArrayList<>();
        for (PredictionEngine.LearnedEntry w : e.getLearnedEntries()) if (!w.word.equals(but)) out.add(w.word);
        return out;
    }

    @Test
    public void newWordsStayAndOldOnesGo() throws Exception {
        Context ctx = RuntimeEnvironment.getApplication();
        int today = (int) (System.currentTimeMillis() / 86400000L);
        JSONObject words = new JSONObject(), days = new JSONObject();
        for (int i = 0; i < 10000; i++) {
            words.put(word(i), i < 3000 ? 9 : 1);
            days.put(word(i), i % 2 == 0 ? today - 10 : today - 1);   // every other word is old
        }
        ctx.getSharedPreferences("bb_keyboard_learned_prefs", Context.MODE_PRIVATE).edit()
                .putString("words_v1", words.toString()).putString("word_day_v1", days.toString()).commit();
        KeyboardPreferences prefs = new KeyboardPreferences(ctx);
        prefs.setEnabledLanguages(Arrays.asList("en"));
        PredictionEngine e = new PredictionEngine(ctx, prefs);
        e.setActiveLatinLanguage("en");

        java.lang.reflect.Field kept = PredictionEngine.class.getDeclaredField("learnedWords");
        kept.setAccessible(true);
        assertEquals(10000, ((Map<?, ?>) kept.get(e)).size());   // full, and nothing dropped yet

        e.learnFullSentence("brandnewword");
        Set<String> left = new HashSet<>();
        int old = 0, recent = 0;
        for (Object w : ((Map<?, ?>) kept.get(e)).keySet()) left.add((String) w);
        assertEquals(9000, left.size());
        assertTrue("the word just typed", left.contains("brandnewword"));
        for (int i = 0; i < 10000; i++) {
            if (i < 3000) assertTrue("typed often", left.contains(word(i)));
            else if (left.contains(word(i))) { if (i % 2 == 0) old++; else recent++; }
        }
        assertEquals("every recent word stays", 3500, recent);
        assertEquals(9000 - 1 - 3000 - 3500, old);
    }
}
