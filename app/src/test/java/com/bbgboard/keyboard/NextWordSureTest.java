package com.bbgboard.keyboard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/** A learned next word is offered once it was typed there twice; one typed there once fades. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class NextWordSureTest {

    private final Context ctx = RuntimeEnvironment.getApplication();
    private final int today = (int) (System.currentTimeMillis() / 86400000L);

    private PredictionEngine engine() {
        KeyboardPreferences prefs = new KeyboardPreferences(ctx);
        prefs.setEnabledLanguages(Arrays.asList("en", "ar"));
        PredictionEngine e = new PredictionEngine(ctx, prefs);
        e.setActiveLatinLanguage("en");
        return e;
    }

    private static List<String> after(PredictionEngine e, String before2, String before, boolean arabic) {
        return e.getThreeSuggestions("", before, before2, arabic);
    }

    @Test
    public void offeredFromTheSecondTime() {
        PredictionEngine e = engine();
        for (boolean arabic : new boolean[] {false, true}) {
            String two = arabic ? "هذا" : "the", one = arabic ? "كتاب" : "window", next = arabic ? "سيارة" : "banana";
            e.learnWordAndTransition(next, one, two, arabic);
            assertFalse(after(e, "", one, arabic).contains(next));
            assertFalse(after(e, two, one, arabic).contains(next));
            e.learnWordAndTransition(next, one, two, arabic);
            assertTrue(after(e, "", one, arabic).contains(next));
            assertEquals(next, after(e, two, one, arabic).stream().filter(w -> w.equals(next)).findFirst().orElse(""));
        }
    }

    @Test
    public void aBundledNextWordCountsFromTheFirstTime() {
        PredictionEngine e = engine();
        e.learnWordAndTransition("luck", "good", "", false);
        // The user's own use puts it ahead of the other bundled ones.
        List<String> s = after(e, "", "good", false);
        assertTrue(s.toString(), s.contains("luck"));
    }

    @Test
    public void deletingTheWordUndoesBothLinks() {
        PredictionEngine e = engine();
        e.learnWordAndTransition("banana", "window", "the", false);
        e.unlearnWord("banana", "window", "the");
        e.flushPendingSaveBlocking();
        LearnedStore.Data d = LearnedStore.of(ctx).load();
        assertNull(d.next.get("window"));
        assertNull(d.nextAfterTwo.get("the\u001Fwindow"));
    }

    @Test
    public void pairsTypedOnceFadeAndRepeatedOnesStay() {
        LearnedStore.Data d = new LearnedStore.Data();
        d.words.put("window", 9);
        d.days.put("window", today);
        for (String[] p : new String[][] {{"old", "banana"}, {"fresh", "orange"}, {"undated", "apple"}}) {
            d.next.put(p[0], new java.util.HashMap<>(Collections.singletonMap(p[1], 1)));
            d.nextAfterTwo.put("a\u001F" + p[0], new java.util.HashMap<>(Collections.singletonMap(p[1], 1)));
        }
        d.next.put("often", new java.util.HashMap<>(Collections.singletonMap("table", 2)));
        d.nextDays.put("old", new java.util.HashMap<>(Collections.singletonMap("banana", today - 15)));
        d.nextDays.put("fresh", new java.util.HashMap<>(Collections.singletonMap("orange", today - 14)));
        d.nextAfterTwoDays.put("a\u001Fold", new java.util.HashMap<>(Collections.singletonMap("banana", today - 15)));
        assertTrue(LearnedStore.of(ctx).save(d));

        PredictionEngine e = engine();
        e.learnWordAndTransition("house", "", "", false);   // any typing saves
        e.flushPendingSaveBlocking();
        LearnedStore.Data now = LearnedStore.of(ctx).load();
        assertNull(now.next.get("old"));
        assertNull(now.nextAfterTwo.get("a\u001Fold"));
        assertEquals(1, (int) now.next.get("fresh").get("orange"));
        assertEquals(today - 14, (int) now.nextDays.get("fresh").get("orange"));
        assertEquals(today, (int) now.nextDays.get("undated").get("apple"));
        assertEquals(2, (int) now.next.get("often").get("table"));
        assertNull(now.nextDays.get("often"));
    }

    @Test
    public void aDatabaseWithoutDaysIsKept() {
        try (SQLiteDatabase db = ctx.openOrCreateDatabase("learned.db", Context.MODE_PRIVATE, null)) {
            db.execSQL("CREATE TABLE words (word TEXT PRIMARY KEY, count INTEGER NOT NULL, languages TEXT, small INTEGER, capital INTEGER, day INTEGER) WITHOUT ROWID");
            for (String t : new String[] {"next_words", "next_words_after_two"}) {
                db.execSQL("CREATE TABLE " + t + " (before TEXT PRIMARY KEY, words TEXT NOT NULL) WITHOUT ROWID");
                db.execSQL("INSERT INTO " + t + " VALUES ('window', '{\"table\":3}')");
            }
            db.execSQL("INSERT INTO words (word, count) VALUES ('window', 5)");
            db.setVersion(1);
        }
        LearnedStore.Data d = LearnedStore.of(ctx).load();
        assertEquals(5, (int) d.words.get("window"));
        assertEquals(3, (int) d.next.get("window").get("table"));
        assertEquals(3, (int) d.nextAfterTwo.get("window").get("table"));
        assertTrue(LearnedStore.of(ctx).save(d));
    }
}
