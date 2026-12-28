package com.bbgboard.keyboard;

import static org.junit.Assert.assertEquals;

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

/** Learned words not typed again go after 14 days (typed once) or 30 (twice); three times stays. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class LearnedFadeTest {

    @Test
    public void onceTwoWeeksTwiceAMonth() throws Exception {
        Context ctx = RuntimeEnvironment.getApplication();
        int today = (int) (System.currentTimeMillis() / 86400000L);
        JSONObject words = new JSONObject(), days = new JSONObject();
        Object[][] all = {{"xqzoncekept", 1, 14}, {"xqzoncegone", 1, 15}, {"xqztwicekept", 2, 30},
                {"xqztwicegone", 2, 31}, {"xqzthrice", 3, 400}};
        for (Object[] w : all) {
            words.put((String) w[0], w[1]);
            days.put((String) w[0], today - (Integer) w[2]);
        }
        words.put("xqznoday", 1);   // saved before days were kept: its time starts now
        ctx.getSharedPreferences("bb_keyboard_learned_prefs", Context.MODE_PRIVATE).edit()
                .putString("words_v1", words.toString()).putString("word_day_v1", days.toString()).commit();
        KeyboardPreferences prefs = new KeyboardPreferences(ctx);
        prefs.setEnabledLanguages(Arrays.asList("en"));
        PredictionEngine e = new PredictionEngine(ctx, prefs);
        java.lang.reflect.Field kept = PredictionEngine.class.getDeclaredField("learnedWords");
        kept.setAccessible(true);
        Set<Object> left = new HashSet<>();
        for (Object w : ((Map<?, ?>) kept.get(e)).keySet()) if (((String) w).startsWith("xqz")) left.add(w);
        assertEquals(new HashSet<Object>(Arrays.asList("xqzoncekept", "xqztwicekept", "xqzthrice", "xqznoday")), left);
    }
}
