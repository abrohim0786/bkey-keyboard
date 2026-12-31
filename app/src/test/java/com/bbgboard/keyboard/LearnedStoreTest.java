package com.bbgboard.keyboard;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;

import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.util.Arrays;
import java.util.Collections;

/** The learned words: moved whole from earlier versions, and saved a row at a time. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class LearnedStoreTest {

    private final Context ctx = RuntimeEnvironment.getApplication();
    private final int today = (int) (System.currentTimeMillis() / 86400000L);

    private PredictionEngine engine() {
        KeyboardPreferences prefs = new KeyboardPreferences(ctx);
        prefs.setEnabledLanguages(Arrays.asList("en"));
        PredictionEngine e = new PredictionEngine(ctx, prefs);
        e.setActiveLatinLanguage("en");
        return e;
    }

    /** Refuses every later write to a word's row, so a save that touches it fails. */
    private void freeze(String word) {
        for (String when : new String[]{"INSERT ON words WHEN NEW", "DELETE ON words WHEN OLD"}) {
            LearnedStore.of(ctx).getWritableDatabase().execSQL("CREATE TRIGGER freeze_" + when.charAt(0) + " BEFORE " + when
                    + ".word = '" + word + "' BEGIN SELECT RAISE(ABORT, 'written'); END");
        }
    }

    @Test
    public void wordsOfAnEarlierVersionMoveWhole() throws Exception {
        SharedPreferences old = ctx.getSharedPreferences("bb_keyboard_learned_prefs", Context.MODE_PRIVATE);
        old.edit().putString("words_v1", new JSONObject().put("bkeyish", 7).put("o'neil\"s", 3).put("كلمتي", 4).toString())
                .putString("bigrams_v1", new JSONObject().put("bkeyish", new JSONObject().put("board", 5)).toString())
                .putString("trigrams_v1", new JSONObject().put("my\u001Fbkeyish", new JSONObject().put("board", 2)).toString())
                .putString("word_lang_v1", new JSONObject().put("bkeyish", "en,fr").toString())
                .putString("word_case_v1", new JSONObject().put("bkeyish", "1,6").toString())
                .putString("word_day_v1", new JSONObject().put("bkeyish", today - 2).toString())
                .putBoolean("cleanup_v17_done", true).commit();
        for (int read = 0; read < 2; read++) {   // as it moves, then from the database
            LearnedStore.Data d = LearnedStore.of(ctx).load();
            assertEquals(3, d.words.size());
            assertEquals(7, (int) d.words.get("bkeyish"));
            assertEquals(3, (int) d.words.get("o'neil\"s"));
            assertEquals(4, (int) d.words.get("كلمتي"));
            assertEquals(Collections.singletonMap("board", 5), d.next.get("bkeyish"));
            assertEquals(Collections.singletonMap("board", 2), d.nextAfterTwo.get("my\u001Fbkeyish"));
            assertEquals("en,fr", d.languages.get("bkeyish"));
            assertArrayEquals(new int[]{1, 6}, d.cases.get("bkeyish"));
            assertEquals(today - 2, (int) d.days.get("bkeyish"));
        }
        assertFalse(old.contains("words_v1") || old.contains("bigrams_v1") || old.contains("word_day_v1"));
        assertTrue(old.getBoolean("cleanup_v17_done", false));   // the other marks in that file stay
        assertEquals("Bkeyish", engine().preferredCase("bkeyish"));
    }

    @Test
    public void aSaveWritesOnlyWhatChanged() {
        PredictionEngine e = engine();
        for (String w : new String[]{"firstwordx", "secondwordx"}) e.learnWordAndTransition(w, "", "", false, true, true);
        e.flushPendingSaveBlocking();
        freeze("firstwordx");
        e.learnWordAndTransition("secondwordx", "", "", false, true, true);
        e.flushPendingSaveBlocking();
        assertEquals(2, (int) LearnedStore.of(ctx).load().words.get("secondwordx"));
        assertEquals(1, (int) LearnedStore.of(ctx).load().words.get("firstwordx"));

        // A save that fails keeps what it had for the next one.
        e.learnWordAndTransition("firstwordx", "", "", false, true, true);
        e.learnWordAndTransition("thirdwordx", "", "", false, true, true);
        e.flushPendingSaveBlocking();
        assertFalse(LearnedStore.of(ctx).load().words.containsKey("thirdwordx"));
        for (String t : new String[]{"freeze_I", "freeze_D"}) LearnedStore.of(ctx).getWritableDatabase().execSQL("DROP TRIGGER " + t);
        e.learnWordAndTransition("fourthwordx", "", "", false, true, true);
        e.flushPendingSaveBlocking();
        LearnedStore.Data d = LearnedStore.of(ctx).load();
        assertEquals(2, (int) d.words.get("firstwordx"));
        assertTrue(d.words.containsKey("thirdwordx") && d.words.containsKey("fourthwordx"));
    }

    @Test
    public void theKeyboardAndTheSettingsSeeEachOther() {
        PredictionEngine keyboard = engine(), settings = engine();
        for (int i = 0; i < 4; i++) keyboard.learnWordAndTransition("bkeyishword", "hello", "", false, true, true);
        keyboard.flushPendingSaveBlocking();
        assertEquals(1, settings.getLearnedWordCount());
        assertTrue(keyboard.getThreeSuggestions("bkeyi", "", "", false).contains("bkeyishword"));
        settings.removeLearnedWord("bkeyishword");
        assertFalse(keyboard.getThreeSuggestions("bkeyi", "", "", false).contains("bkeyishword"));
        LearnedStore.Data d = LearnedStore.of(ctx).load();
        assertFalse(d.words.containsKey("bkeyishword") || d.next.containsKey("hello"));

        keyboard.learnWordAndTransition("anotherwordx", "", "", false, true, true);
        keyboard.flushPendingSaveBlocking();
        settings.clearAllLearnedData();
        try (Cursor c = LearnedStore.of(ctx).getReadableDatabase().rawQuery("SELECT * FROM words", null)) {
            assertEquals(0, c.getCount());
        }
        assertEquals(0, keyboard.getLearnedWordCount());
    }
}
