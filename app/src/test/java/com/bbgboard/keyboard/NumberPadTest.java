package com.bbgboard.keyboard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.graphics.RectF;
import android.view.View;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ServiceController;
import org.robolectric.annotation.Config;

/** The number pad: four straight columns and a gap between its rows, at every size, on every screen. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class NumberPadTest {

    @Test @Config(qualifiers = "w411dp-h843dp-port") public void phone() throws Exception { all(); }
    @Test @Config(qualifiers = "w360dp-h592dp-port") public void smallPhone() throws Exception { all(); }
    @Test @Config(qualifiers = "w891dp-h363dp-land") public void phoneSideways() throws Exception { all(); }
    @Test @Config(qualifiers = "w640dp-h312dp-land") public void smallPhoneSideways() throws Exception { all(); }
    @Test @Config(qualifiers = "w960dp-h367dp-land") public void coverScreenSideways() throws Exception { all(); }
    @Test @Config(qualifiers = "w673dp-h793dp-port") public void foldable() throws Exception { all(); }
    @Test @Config(qualifiers = "w900dp-h625dp-land") public void foldableSideways() throws Exception { all(); }

    private void all() throws Exception {
        int[] styles = {KeyboardPreferences.STYLE_GBOARD_MATERIAL, KeyboardPreferences.STYLE_GBOARD_SOFT_ROUND,
                KeyboardPreferences.STYLE_GBOARD_BORDERLESS};
        for (int style : styles) for (float scale : new float[]{0.64f, KeyboardPreferences.DEFAULT_KEYBOARD_SCALE, 1.45f}) {
            check(style, scale);
        }
    }

    @SuppressWarnings("unchecked")
    private void check(int style, float scale) throws Exception {
        KeyboardPreferences prefs = new KeyboardPreferences(RuntimeEnvironment.getApplication());
        for (String mode : new String[]{"", "_land", "_wide", "_wide_land"}) prefs.setKeyboardScale(mode, scale);
        prefs.setKeyboardStyle(style);
        ServiceController<BlackBerryImeService> service = Robolectric.buildService(BlackBerryImeService.class).create();
        BlackBerryImeService ime = service.get();
        ime.onCreateInputView();
        Field f = BlackBerryImeService.class.getDeclaredField("keyboardView");
        f.setAccessible(true);
        BlackBerryKeyboardView view = (BlackBerryKeyboardView) f.get(ime);
        view.setNumericFieldMode(true);
        android.util.DisplayMetrics dm = view.getResources().getDisplayMetrics();
        view.measure(View.MeasureSpec.makeMeasureSpec(dm.widthPixels, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(dm.heightPixels, View.MeasureSpec.AT_MOST));
        view.layout(0, 0, view.getMeasuredWidth(), view.getMeasuredHeight());

        Field r = BlackBerryKeyboardView.class.getDeclaredField("rows");
        r.setAccessible(true);
        List<List<BlackBerryKeyboardView.KeyDef>> rows = (List<List<BlackBerryKeyboardView.KeyDef>>) r.get(view);
        Method gap = BlackBerryKeyboardView.class.getDeclaredMethod("styleRowGapPx");
        gap.setAccessible(true);
        Field cut = BlackBerryKeyboardView.class.getDeclaredField("tabletKeyGapY");
        cut.setAccessible(true);
        Method pad = BlackBerryKeyboardView.class.getDeclaredMethod("numericGapPx");
        pad.setAccessible(true);
        String where = "style " + style + " scale " + scale;
        for (int i = 0; i < 4; i++) {
            for (int c = 0; c < 4; c++) {
                RectF key = rows.get(i).get(c).rect, top = rows.get(0).get(c).rect;
                assertEquals(where + " column " + c, top.left, key.left, 0.5f);
                assertEquals(where + " column " + c, top.right, key.right, 0.5f);
                if (c > 0) assertEquals(where + " gap in row " + i, rows.get(i).get(c - 1).rect.right, key.left, 0.5f);
            }
        }
        float between = ((Float) gap.invoke(view) + 2f * ((Float) cut.get(view) + (Float) pad.invoke(view))) / dm.density;
        assertTrue(where + ": " + between + "dp between rows", between >= 3.5f);
        service.destroy();   // or every keyboard opened here stays in memory
    }
}
