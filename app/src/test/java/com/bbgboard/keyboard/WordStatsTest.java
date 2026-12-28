package com.bbgboard.keyboard;

import static org.junit.Assert.assertEquals;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.HashMap;
import java.util.Map;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/** Counting a word saves both counts at once, with the same numbers as counting each on its own. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class WordStatsTest {

    @Test
    public void bothCountsAreTheSameAsOneByOne() {
        Context ctx = RuntimeEnvironment.getApplication();
        KeyboardPreferences prefs = new KeyboardPreferences(ctx);
        SharedPreferences sp = ctx.getSharedPreferences("bb_keyboard_settings_v7", Context.MODE_PRIVATE);
        String[] langs = {"en", "ar", null, "pt_br", "en", "", "ar", "en"};
        for (int start : new int[]{0, 41, 1_999_999_998}) {
            for (String l : langs) sp.edit().putInt("stat_lang_" + l, start).commit();
            sp.edit().putInt("stat_words_total", start).putString("other", "kept").commit();
            Map<String, Object> before = new HashMap<>(sp.getAll());

            for (int i = 0; i < 40; i++) {   // as it was: one count after the other
                String l = langs[i % langs.length];
                prefs.addStat("stat_words_total", 1);
                if (l != null) prefs.addStat("stat_lang_" + l, 1);
            }
            Map<String, Object> oneByOne = new HashMap<>(sp.getAll());

            SharedPreferences.Editor back = sp.edit().clear();
            for (Map.Entry<String, Object> e : before.entrySet()) {
                if (e.getValue() instanceof Integer) back.putInt(e.getKey(), (Integer) e.getValue());
                else if (e.getValue() instanceof Boolean) back.putBoolean(e.getKey(), (Boolean) e.getValue());
                else if (e.getValue() instanceof String) back.putString(e.getKey(), (String) e.getValue());
                else throw new AssertionError(e.getKey());
            }
            back.commit();
            for (int i = 0; i < 40; i++) prefs.recordWord(langs[i % langs.length]);
            assertEquals(oneByOne, new HashMap<>(sp.getAll()));   // every setting, not only the counts
        }
    }
}
