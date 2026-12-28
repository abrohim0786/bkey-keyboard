package com.bbgboard.keyboard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

/** A suggestion too long for its slot shows a step or two smaller when more of it fits. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "w390dp-h800dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class BarWordSizeTest {

    private static Object get(BlackBerryKeyboardView v, String name) throws Exception {
        Field f = BlackBerryKeyboardView.class.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(v);
    }

    @Test
    public void onlyLongWordsShrinkAndNoneOverflows() throws Exception {
        String[] words = {"the", "hello", "من", "responsibility", "internationalization", "والاستراتيجيات",
                "فسيكفيكهموهاوالاستراتيجيات", "Donaudampfschifffahrtsgesellschaft"};
        Method size = BlackBerryKeyboardView.class.getDeclaredMethod("barWordSize", String.class, RectF.class, Paint.class);
        size.setAccessible(true);
        Method cut = BlackBerryKeyboardView.class.getDeclaredMethod("ellipsizeWord", String.class, float.class, Paint.class);
        cut.setAccessible(true);
        for (int level = 0; level <= 5; level++) {
            for (int width : new int[]{480, 780, 1600}) {
                KeyboardPreferences prefs = new KeyboardPreferences(RuntimeEnvironment.getApplication());
                prefs.setSuggestionTextLevel(level);
                BlackBerryKeyboardView v = new BlackBerryKeyboardView(RuntimeEnvironment.getApplication(), prefs, null);
                v.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(1600, View.MeasureSpec.AT_MOST));
                v.layout(0, 0, width, v.getMeasuredHeight());
                v.setToolbarIdleMode(false);
                v.setSuggestions(Arrays.asList(words[4], words[6], words[0]));
                v.draw(new Canvas(Bitmap.createBitmap(width, v.getHeight(), Bitmap.Config.ARGB_8888)));
                Paint paint = (Paint) get(v, "sugTextPaint");
                float normal = paint.getTextSize();
                float density = RuntimeEnvironment.getApplication().getResources().getDisplayMetrics().density;
                for (RectF slot : (RectF[]) get(v, "suggestionRects")) {
                    float room = slot.width() - 10f * density;
                    for (String w : words) {
                        float s = (Float) size.invoke(v, w, slot, paint);
                        int before = ((String) cut.invoke(v, w, room, paint)).length();
                        if (paint.measureText(w) <= room) {
                            assertEquals(w, normal, s, 0f);
                            continue;
                        }
                        float unit = normal / (1f + 0.08f * level) * 0.08f;
                        assertTrue(w, s == normal || Math.abs(normal - unit - s) < 0.01f || Math.abs(normal - 2 * unit - s) < 0.01f);
                        // Two steps only when one is not enough.
                        paint.setTextSize(normal - unit);
                        assertTrue(w, paint.measureText(w) > room || Math.abs(normal - unit - s) < 0.01f);
                        paint.setTextSize(s);
                        String shown = (String) cut.invoke(v, w, room, paint);
                        // Smaller only when that shows more letters of the word.
                        assertTrue(w, s == normal || shown.equals(w) || shown.length() > before);
                        assertTrue(w, shown.length() <= 2 || paint.measureText(shown) <= room);
                        paint.setTextSize(normal);
                    }
                }
            }
        }
    }
}
