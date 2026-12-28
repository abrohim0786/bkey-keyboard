package com.bbgboard.keyboard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.robolectric.Shadows.shadowOf;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Looper;
import java.time.Duration;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/** The typing counts are saved together when typing pauses, and none is lost or counted twice. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class WordStatsTest {
    private KeyboardPreferences prefs, settingsPage;
    private SharedPreferences sp;

    @Before
    public void setUp() {
        Context ctx = RuntimeEnvironment.getApplication();
        prefs = new KeyboardPreferences(ctx);
        settingsPage = new KeyboardPreferences(ctx);   // the settings open their own
        prefs.resetTypingStats();
        sp = ctx.getSharedPreferences("bb_keyboard_settings_v7", Context.MODE_PRIVATE);
    }

    private static void pass(long ms) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms));
    }

    @Test
    public void savedOnceTypingPauses() {
        sp.edit().putInt("stat_words_total", 41).putString("other", "kept").commit();
        for (int i = 0; i < 5; i++) {
            prefs.recordWord(i % 2 == 0 ? "en" : "ar");
            pass(1000);
        }
        prefs.recordWord(null);
        assertEquals("not while typing", 41, sp.getInt("stat_words_total", 0));
        assertEquals("the page is right already", 47, settingsPage.getStat("stat_words_total"));
        pass(8000);
        assertEquals(47, sp.getInt("stat_words_total", 0));
        assertEquals(3, sp.getInt("stat_lang_en", 0));
        assertEquals(2, sp.getInt("stat_lang_ar", 0));
        assertEquals("not twice", 47, settingsPage.getStat("stat_words_total"));
        assertEquals("kept", sp.getString("other", ""));
        pass(60000);
        assertEquals(47, sp.getInt("stat_words_total", 0));
    }

    @Test
    public void typingWithoutAPauseIsSavedEveryMinute() {
        for (int i = 0; i < 70; i++) {
            prefs.recordWord("en");
            pass(1000);
        }
        assertEquals(60, sp.getInt("stat_words_total", 0), 1);
        assertEquals(70, settingsPage.getStat("stat_words_total"));
    }

    @Test
    public void closingSavesAndClearingClears() {
        prefs.recordWord("en");
        prefs.addStat("stat_saved_keys", 7);
        prefs.savePendingStats();
        assertEquals(1, sp.getInt("stat_words_total", 0));
        assertEquals(7, sp.getInt("stat_saved_keys", 0));
        prefs.recordWord("en");
        settingsPage.resetTypingStats();
        assertEquals(0, settingsPage.getStat("stat_words_total"));
        pass(60000);
        assertFalse(sp.contains("stat_words_total"));
    }

    @Test
    public void theCountStopsAtItsLimit() {
        sp.edit().putInt("stat_words_total", 1_999_999_998).commit();
        for (int i = 0; i < 5; i++) prefs.recordWord("en");
        prefs.savePendingStats();
        assertEquals(2_000_000_000, sp.getInt("stat_words_total", 0));
    }
}
