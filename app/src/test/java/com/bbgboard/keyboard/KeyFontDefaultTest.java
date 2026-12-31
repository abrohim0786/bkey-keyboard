package com.bbgboard.keyboard;

import static org.junit.Assert.assertEquals;

import android.content.Context;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/** The key letter size: a new default for whoever never changed it, and every chosen size as it was. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class KeyFontDefaultTest {

    private static float shownFor(Float saved) {
        Context ctx = RuntimeEnvironment.getApplication();
        android.content.SharedPreferences.Editor e =
                ctx.getSharedPreferences("bb_keyboard_settings_v7", Context.MODE_PRIVATE).edit().clear();
        if (saved != null) e.putFloat("key_font_scale", saved);
        e.commit();
        return new KeyboardPreferences(ctx).getKeyFontScale();
    }

    @Test
    public void newInstallsAndUntouchedSizesGetTheNewDefault() {
        assertEquals(1.0609f, shownFor(null), 0f);
        for (float old : new float[]{1.0f, 1.02f, 1.03f}) assertEquals(1.0609f, shownFor(old), 0f);
    }

    @Test
    public void aSizeChosenBeforeStaysAsItWas() {
        for (int percent = 50; percent <= 130; percent++) {   // the slider's steps until now
            if (percent == 100) continue;
            float chosen = percent / 100f * 1.03f;
            assertEquals(percent + "%", chosen, shownFor(chosen), 0.0001f);
        }
    }

    @Test
    public void theLargestIs127() {
        KeyboardPreferences p = new KeyboardPreferences(RuntimeEnvironment.getApplication());
        p.setKeyFontScale(9f);
        assertEquals(127, Math.round(p.getKeyFontScale() / KeyboardPreferences.DEFAULT_KEY_FONT_SCALE * 100));
        for (int percent = 50; percent <= 127; percent++) {   // every step is kept and shown again as chosen
            p.setKeyFontScale(percent / 100f * KeyboardPreferences.DEFAULT_KEY_FONT_SCALE);
            assertEquals(percent, Math.round(p.getKeyFontScale() / KeyboardPreferences.DEFAULT_KEY_FONT_SCALE * 100));
        }
    }
}
