package com.bbgboard.keyboard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** A key's letter keeps off the small hint in its corner; letters with no hint keep their size and line. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "w390dp-h844dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class HintClearTest {

    private static class Drawn {
        final Path ink = new Path();
        float x, y, size;
        boolean hint;
    }

    /** Collects every text the keys draw. */
    private static class Recorder extends Canvas {
        final List<Drawn> texts = new ArrayList<>();

        Recorder() {
            super(Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888));
        }

        @Override
        public void drawText(String text, float x, float y, Paint paint) {
            Drawn d = new Drawn();
            paint.getTextPath(text, 0, text.length(), x, y, d.ink);
            d.x = x;
            d.y = y;
            d.size = paint.getTextSize();
            d.hint = paint.getTextAlign() == Paint.Align.LEFT;
            texts.add(d);
        }
    }

    private static List<Drawn> keys(String lang, float height) throws Exception {
        Context ctx = RuntimeEnvironment.getApplication();
        KeyboardPreferences prefs = new KeyboardPreferences(ctx);
        prefs.setEnabledLanguages(Arrays.asList(lang));
        prefs.setBanglaLayout(1);
        prefs.setKeyboardStyle(KeyboardPreferences.STYLE_GBOARD_MATERIAL);
        prefs.setKeyboardScale("", height * KeyboardPreferences.DEFAULT_KEYBOARD_SCALE);
        BlackBerryKeyboardView v = new BlackBerryKeyboardView(ctx, prefs, new SoundController(ctx, prefs));
        v.switchToLanguage(lang);
        int w = ctx.getResources().getDisplayMetrics().widthPixels;
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.AT_MOST));
        v.layout(0, 0, w, v.getMeasuredHeight());
        v.draw(new Recorder());   // sets the text sizes
        Method draw = BlackBerryKeyboardView.class.getDeclaredMethod("drawKeyLayer", Canvas.class, int.class, long.class);
        draw.setAccessible(true);
        Recorder r = new Recorder();
        draw.invoke(v, r, 0, 0L);
        return r.texts;
    }

    @Test
    public void banglaLettersKeepOffTheirHints() throws Exception {
        for (float height : new float[]{0.62f, 0.8f, 1f}) {
            int pairs = 0;
            Drawn hint = null;
            for (Drawn d : keys(KeyboardPreferences.LANG_BN, height)) {   // a key draws its hint, then its letter
                if (d.hint) { hint = d; continue; }
                if (hint != null) {
                    pairs++;
                    Path both = new Path(d.ink);
                    assertTrue(both.op(hint.ink, Path.Op.INTERSECT));
                    assertTrue(height + " key at " + d.x + "," + d.y, both.isEmpty());
                }
                hint = null;
            }
            assertTrue(height + " pairs " + pairs, pairs >= 25);
        }
    }

    @Test
    public void lettersWithoutHintsStayOnOneLineAndSize() throws Exception {
        List<Drawn> letters = keys(KeyboardPreferences.LANG_EN, 1f);
        for (int i = 1; i < 10; i++) {   // Q to P
            assertEquals(letters.get(0).size, letters.get(i).size, 0f);
            assertEquals(letters.get(0).y, letters.get(i).y, 0.01f);
        }
    }
}
