package com.bbgboard.keyboard;

import static org.junit.Assert.assertEquals;

import android.app.Activity;
import android.graphics.RectF;
import android.view.View;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/** The room around the default keys: one set for phones under 400dp wide, a wider one from 400dp up. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class KeyGapTest {

    @Test
    @Config(qualifiers = "sw399dp-w399dp-h844dp-port-xxhdpi")
    public void narrowPhone() throws Exception {
        check(4.6f, 5f, 4.4f, 10f);
    }

    @Test
    @Config(qualifiers = "sw320dp-w320dp-h640dp-port-xhdpi")
    public void smallPhone() throws Exception {
        check(4.6f, 5f, 4.4f, 10f);
    }

    @Test
    @Config(qualifiers = "sw400dp-w400dp-h844dp-port-xxhdpi")
    public void widePhone() throws Exception {
        check(4.67f, 5.33f, 4.67f, 11f);
    }

    @Test
    @Config(qualifiers = "sw443dp-w443dp-h700dp-port-450dpi")
    public void widePhoneWithAnOddDensity() throws Exception {
        check(4.67f, 5.33f, 4.67f, 11f);
    }

    @SuppressWarnings("unchecked")
    private static void check(float edge, float between, float betweenNarrow, float rowGap) throws Exception {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        float dp = activity.getResources().getDisplayMetrics().density;
        int w = activity.getResources().getDisplayMetrics().widthPixels;
        Method shape = BlackBerryKeyboardView.class.getDeclaredMethod("neoKeyShape",
                BlackBerryKeyboardView.KeyDef.class, RectF.class);
        shape.setAccessible(true);
        Field rowsField = BlackBerryKeyboardView.class.getDeclaredField("rows");
        rowsField.setAccessible(true);
        for (float size : new float[] {0.64f, KeyboardPreferences.DEFAULT_KEYBOARD_SCALE, 1.45f}) {
            for (String lang : new String[] {"en", "fr", "ar", "fa", "ru", "uk", "de", "sv"}) {
                KeyboardPreferences prefs = new KeyboardPreferences(activity);
                prefs.setEnabledLanguages(Arrays.asList(lang));
                prefs.setKeyboardScale("", size);
                BlackBerryKeyboardView v = new BlackBerryKeyboardView(activity, prefs, new SoundController(activity, prefs));
                v.switchToLanguage(lang);
                v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(3000, View.MeasureSpec.AT_MOST));
                v.layout(0, 0, w, v.getMeasuredHeight());
                List<List<BlackBerryKeyboardView.KeyDef>> rows =
                        (List<List<BlackBerryKeyboardView.KeyDef>>) rowsField.get(v);
                String where = lang + " size " + size;
                RectF a = new RectF(), b = new RectF();
                List<BlackBerryKeyboardView.KeyDef> top = rows.get(0);
                shape.invoke(v, top.get(0), a);
                shape.invoke(v, top.get(1), b);
                assertEquals(where + " edge", edge * dp, a.left, 1.1f);
                assertEquals(where + " between", (top.size() >= 11 ? betweenNarrow : between) * dp, b.left - a.right, 1.1f);
                shape.invoke(v, top.get(top.size() - 1), b);
                assertEquals(where + " same on both sides", a.left, w - b.right, 1.1f);
                List<BlackBerryKeyboardView.KeyDef> bottom = rows.get(rows.size() - 1);
                shape.invoke(v, bottom.get(0), a);
                shape.invoke(v, bottom.get(1), b);
                assertEquals(where + " bottom row edge", edge * dp, a.left, 1.1f);
                assertEquals(where + " bottom row between", between * dp, b.left - a.right, 1.1f);
                for (List<BlackBerryKeyboardView.KeyDef> row : rows) {
                    float gap = row == bottom || top.size() < 11 ? between : betweenNarrow;
                    for (int i = 0; i + 1 < row.size(); i++) {
                        shape.invoke(v, row.get(i), a);
                        shape.invoke(v, row.get(i + 1), b);
                        assertEquals(where + " beside " + row.get(i).main, gap * dp, b.left - a.right, 1.1f);
                        if (row == bottom) {
                            assertEquals(where + " bottom row top", a.top, b.top, 0.1f);
                            assertEquals(where + " bottom row bottom", a.bottom, b.bottom, 0.1f);
                        }
                    }
                }
                for (int i = 0; i + 1 < rows.size(); i++) {
                    shape.invoke(v, rows.get(i).get(1), a);
                    shape.invoke(v, rows.get(i + 1).get(1), b);
                    assertEquals(where + " under row " + i, rowGap * dp, b.top - a.bottom, 1.1f);
                }
            }
        }
    }
}
