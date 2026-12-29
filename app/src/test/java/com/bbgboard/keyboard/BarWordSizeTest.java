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

/** A suggestion too long for its slot is narrowed by up to 20%, its height kept, before it is cut. */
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
    public void onlyLongWordsAreNarrowedAndNoneOverflows() throws Exception {
        String[] words = {"the", "hello", "من", "responsibility", "internationalization", "والاستراتيجيات",
                "فسيكفيكهموهاوالاستراتيجيات", "Donaudampfschifffahrtsgesellschaft"};
        Method draw = BlackBerryKeyboardView.class.getDeclaredMethod("drawBarWord",
                Canvas.class, String.class, RectF.class, float.class, Paint.class);
        draw.setAccessible(true);
        String[] shown = {null};
        float[] at = new float[3];
        Canvas canvas = new Canvas(Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)) {
            @Override public void drawText(String t, float x, float y, Paint p) {
                shown[0] = t;
                at[0] = p.getTextScaleX();
                at[1] = p.getTextSize();
                at[2] = p.measureText(t);
            }
        };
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
                        draw.invoke(v, canvas, w, slot, 0f, paint);
                        float natural = paint.measureText(w);
                        assertEquals(w, normal, at[1], 0f);
                        assertEquals(w, 1f, paint.getTextScaleX(), 0f);
                        if (natural <= room) {
                            assertEquals(w, 1f, at[0], 0f);
                            assertEquals(w, shown[0]);
                        } else if (natural * 0.8f < room) {
                            assertEquals(w, room / natural, at[0], 0.001f);
                            assertEquals(w, shown[0]);
                        } else {
                            assertEquals(w, 0.8f, at[0], 0f);
                        }
                        assertTrue(w + " " + shown[0] + " " + at[2] + " in " + room + " at " + at[0], shown[0].length() <= 2
                                || at[2] <= room + (at[0] == 0.8f ? 0f : 3f * density));   // letters are placed on whole pixels
                    }
                }
            }
        }
    }

    /** An email address: the name above, the rest below, both whole letters inside the bar. */
    @Test
    public void anEmailTakesTwoLinesInsideTheBar() throws Exception {
        Method draw = BlackBerryKeyboardView.class.getDeclaredMethod("drawBarWord",
                Canvas.class, String.class, RectF.class, float.class, Paint.class);
        draw.setAccessible(true);
        java.util.List<String> lines = new java.util.ArrayList<>();
        java.util.List<float[]> places = new java.util.ArrayList<>();
        Canvas canvas = new Canvas(Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)) {
            @Override public void drawText(String t, float x, float y, Paint p) {
                lines.add(t);
                places.add(new float[]{y + p.ascent(), y + p.descent(), p.measureText(t)});
            }
        };
        for (float bar : new float[]{0.7f, 1f, 1.25f}) for (int level = 0; level <= 5; level++) {
            KeyboardPreferences prefs = new KeyboardPreferences(RuntimeEnvironment.getApplication());
            prefs.setSuggestionTextLevel(level);
            prefs.setSuggestionBarScale(bar);
            BlackBerryKeyboardView v = new BlackBerryKeyboardView(RuntimeEnvironment.getApplication(), prefs, null);
            v.measure(View.MeasureSpec.makeMeasureSpec(780, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(1600, View.MeasureSpec.AT_MOST));
            v.layout(0, 0, 780, v.getMeasuredHeight());
            v.draw(new Canvas(Bitmap.createBitmap(780, v.getHeight(), Bitmap.Config.ARGB_8888)));
            Paint paint = (Paint) get(v, "sugTextPaint");
            float normal = paint.getTextSize();
            RectF slot = ((RectF[]) get(v, "suggestionRects"))[1];
            for (String mail : new String[]{"sam@mail.com", "snooptiger4@gmail.com", "a.very.long.name.indeed@some-company.example.com"}) {
                lines.clear();
                places.clear();
                draw.invoke(v, canvas, mail, slot, 0f, paint);
                String id = mail + " bar " + bar + " level " + level;
                assertEquals(id, 2, lines.size());
                if (mail.length() < 20) assertEquals(id, mail, lines.get(0) + lines.get(1));
                assertTrue(id, lines.get(1).startsWith("@"));
                assertTrue(id, places.get(0)[0] >= slot.top && places.get(1)[1] <= slot.bottom);
                assertTrue(id, places.get(1)[0] >= places.get(0)[1] - 0.5f);
                for (float[] p : places) assertTrue(id, p[2] <= slot.width() - 2f);
                assertEquals(id, normal, paint.getTextSize(), 0f);
            }
            for (String word : new String[]{"@sam", "a@b", "word"}) {
                lines.clear();
                draw.invoke(v, canvas, word, slot, 0f, paint);
                assertEquals(word, 1, lines.size());
            }
        }
    }
}
