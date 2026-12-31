package com.bbgboard.keyboard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.view.View;

import java.lang.reflect.Field;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/** The keyboard's height on different screens, measured as Android measures the keyboard window. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class KeyboardHeightTest {

    /** The keyboard's height and the height of its keys, in dp, on the current screen. */
    private float[] measure() throws Exception {
        BlackBerryImeService ime = Robolectric.buildService(BlackBerryImeService.class).create().get();
        ime.onCreateInputView();
        Field f = BlackBerryImeService.class.getDeclaredField("keyboardView");
        f.setAccessible(true);
        BlackBerryKeyboardView kv = (BlackBerryKeyboardView) f.get(ime);
        android.util.DisplayMetrics dm = kv.getResources().getDisplayMetrics();
        kv.measure(View.MeasureSpec.makeMeasureSpec(dm.widthPixels, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(dm.heightPixels, View.MeasureSpec.AT_MOST));
        java.lang.reflect.Method rows = BlackBerryKeyboardView.class.getDeclaredMethod("getKeyRowHeight");
        rows.setAccessible(true);
        java.lang.reflect.Method bottom = BlackBerryKeyboardView.class.getDeclaredMethod("getBottomRowHeight");
        bottom.setAccessible(true);
        java.lang.reflect.Method count = BlackBerryKeyboardView.class.getDeclaredMethod("letterRowCount");
        count.setAccessible(true);
        float keys = (Float) rows.invoke(kv) * (Integer) count.invoke(kv) + (Float) bottom.invoke(kv);
        return new float[]{kv.getMeasuredHeight() / dm.density, keys / dm.density, dm.heightPixels / dm.density};
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-port")
    public void phoneUprightKeepsItsSize() throws Exception {
        float[] m = measure();
        float keysAtDefault = (52f * 3 + 50f) * KeyboardPreferences.DEFAULT_KEYBOARD_SCALE;
        assertEquals(keysAtDefault, m[1], 0.5f);
    }

    @Test
    @Config(qualifiers = "w891dp-h411dp-land")
    public void phoneSidewaysKeysTakeAtMost46Percent() throws Exception {
        float[] m = measure();
        assertTrue("keys " + m[1] + "dp of " + m[2], m[1] <= m[2] * 0.46f + 0.5f);
        assertTrue("keyboard " + m[0] + "dp of " + m[2], m[0] < m[2] * 0.7f);
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp-port")
    public void smallPhoneUprightHasItsOwnHeight() throws Exception {
        float[] m = measure();
        float keysAtDefault = (52f * 3 + 50f) * KeyboardPreferences.DEFAULT_KEYBOARD_SCALE * 207f / 240f;
        assertEquals(keysAtDefault, m[1], 0.5f);
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-port")
    public void bottomSpaceRaisesTheKeysWithoutResizingThem() throws Exception {
        float[] plain = measure();
        new KeyboardPreferences(RuntimeEnvironment.getApplication()).setBottomSpaceDp(40);
        float[] raised = measure();
        assertEquals(plain[1], raised[1], 0.01f);
        assertEquals(plain[0] + 40f, raised[0], 0.5f);
    }

    @Test
    @Config(qualifiers = "w891dp-h411dp-land")
    public void bottomSpaceLeavesAPhoneSidewaysAlone() throws Exception {
        float[] plain = measure();
        new KeyboardPreferences(RuntimeEnvironment.getApplication()).setBottomSpaceDp(40);
        assertEquals(plain[0], measure()[0], 0.01f);
    }
}
