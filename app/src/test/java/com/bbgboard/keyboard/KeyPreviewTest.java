package com.bbgboard.keyboard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.view.View;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

/** The key preview: as big as its key, just above it, its letter inside and never smaller than on the key. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "w390dp-h844dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class KeyPreviewTest {

    /** Keeps what the preview draws: its bubble, and its letter's size and ink. */
    private static final class Seen extends Canvas {
        final RectF bubble = new RectF(), ink = new RectF();
        float size;

        Seen(Bitmap b) { super(b); }

        @Override public void drawRoundRect(RectF r, float rx, float ry, Paint p) { bubble.set(r); }

        @Override public void drawText(String t, float x, float y, Paint p) {
            Rect r = new Rect();
            p.getTextBounds(t, 0, t.length(), r);
            float left = x - p.measureText(t) / 2f;
            ink.set(left + r.left, y + r.top, left + r.right, y + r.bottom);
            size = p.getTextSize();
        }
    }

    private static Object get(Object view, String name) throws Exception {
        Field f = BlackBerryKeyboardView.class.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(view);
    }

    @Test
    @SuppressWarnings("unchecked")
    public void everyLetterFitsItsPreview() throws Exception {
        Context ctx = RuntimeEnvironment.getApplication();
        Method draw = BlackBerryKeyboardView.class.getDeclaredMethod("drawKeyPreviewBubble",
                Canvas.class, BlackBerryKeyboardView.KeyDef.class);
        draw.setAccessible(true);
        Method shape = BlackBerryKeyboardView.class.getDeclaredMethod("neoKeyShape",
                BlackBerryKeyboardView.KeyDef.class, RectF.class);
        shape.setAccessible(true);
        RectF key = new RectF();
        for (float size : new float[]{0.8f, KeyboardPreferences.DEFAULT_KEYBOARD_SCALE, 1.45f})
        for (String lang : KeyboardPreferences.ALL_LANGUAGES) {
            for (float text : new float[]{0.5f, KeyboardPreferences.DEFAULT_KEY_FONT_SCALE, KeyboardPreferences.MAX_KEY_FONT_SCALE}) {
                KeyboardPreferences prefs = new KeyboardPreferences(ctx);
                prefs.setEnabledLanguages(Arrays.asList(lang));
                prefs.setBanglaLayout(2);
                prefs.setHindiLayout(1);
                prefs.setKeyFontScale(text);
                prefs.setKeyboardScale("", size);
                BlackBerryKeyboardView v = new BlackBerryKeyboardView(ctx, prefs, null);
                v.switchToLanguage(lang);
                v.measure(View.MeasureSpec.makeMeasureSpec(1170, View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.AT_MOST));
                v.layout(0, 0, 1170, v.getMeasuredHeight());
                Bitmap b = Bitmap.createBitmap(1170, v.getMeasuredHeight(), Bitmap.Config.ARGB_8888);
                v.draw(new Canvas(b));
                float keySize = ((Paint) get(v, "mainTextPaint")).getTextSize();
                float dp = ctx.getResources().getDisplayMetrics().density;
                List<List<BlackBerryKeyboardView.KeyDef>> rows = (List<List<BlackBerryKeyboardView.KeyDef>>) get(v, "rows");
                for (int r = 0; r < rows.size(); r++) {
                    for (BlackBerryKeyboardView.KeyDef k : rows.get(r)) {
                        if (k.type != BlackBerryKeyboardView.KeyType.CHAR || k.main.trim().isEmpty()) continue;
                        Seen seen = new Seen(b);
                        draw.invoke(v, seen, k);
                        String id = lang + " " + k.main + " at " + text + " size " + size;
                        shape.invoke(v, k, key);   // the key as drawn
                        assertEquals(id, (r == 0 ? 5f : 5.5f) * dp, key.top - seen.bubble.bottom, 0.5f);
                        if (r > 0) assertEquals(id, key.height(), seen.bubble.height(), 0.5f);
                        RectF room = new RectF(seen.bubble);
                        room.inset(-0.5f, -0.5f);
                        assertTrue(id + " " + seen.ink + " in " + room, room.contains(seen.ink));
                        assertTrue(id, seen.size >= keySize * 0.999f && seen.size <= keySize * 1.201f);
                    }
                }
            }
        }
    }
}
