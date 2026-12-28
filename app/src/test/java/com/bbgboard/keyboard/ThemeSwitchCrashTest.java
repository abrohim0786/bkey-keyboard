package com.bbgboard.keyboard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;

import android.graphics.Canvas;
import android.view.View;
import android.view.ViewGroup;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.concurrent.TimeUnit;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ServiceController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;

/**
 * Regression tests for the instant crash when switching to Neo RGB LED (or cycling RGB palettes
 * and themes while the IME service is active), and zero-dimension RGB preview tile drawing.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class ThemeSwitchCrashTest {

    @Test
    @Config(qualifiers = "w411dp-h843dp-port")
    public void switchingThemesAndRgbPalettesKeepsDrawersAttachedOnce() throws Exception {
        KeyboardPreferences prefs = new KeyboardPreferences(RuntimeEnvironment.getApplication());
        prefs.setThemeMode(KeyboardPreferences.THEME_GBOARD_WHITE);

        ServiceController<BlackBerryImeService> service =
                Robolectric.buildService(BlackBerryImeService.class).create();
        try {
            BlackBerryImeService ime = service.get();
            View frame = ime.onCreateInputView();
            assertNotNull(frame);
            settle(frame);

            Method rebuild = BlackBerryImeService.class.getDeclaredMethod("rebuildDrawersIfThemeChanged");
            rebuild.setAccessible(true);

            prefs.setThemeMode(KeyboardPreferences.THEME_NEO_RGB_LED);
            rebuild.invoke(ime);
            settle(frame);
            assertDrawersAttachedOnce(ime);

            prefs.setRgbLedPalette(KeyboardPreferences.RGB_PALETTE_CYBER_NEO);
            rebuild.invoke(ime);
            settle(frame);
            assertDrawersAttachedOnce(ime);

            prefs.setRgbLedPalette(KeyboardPreferences.RGB_PALETTE_SINGLE);
            prefs.setRgbSingleColor(0xFF00E5FF);
            rebuild.invoke(ime);
            settle(frame);
            assertDrawersAttachedOnce(ime);

            prefs.setRgbSingleColor(0xFFFF4081);
            rebuild.invoke(ime);
            settle(frame);
            assertDrawersAttachedOnce(ime);

            prefs.setThemeMode(KeyboardPreferences.THEME_BLACKBERRY_DARK);
            rebuild.invoke(ime);
            settle(frame);
            assertDrawersAttachedOnce(ime);

            prefs.setThemeMode(KeyboardPreferences.THEME_GBOARD_WHITE);
            rebuild.invoke(ime);
            settle(frame);
            assertDrawersAttachedOnce(ime);
        } finally {
            service.destroy();
        }
    }

    @Test
    public void neoRgbPreviewDrawsSafelyAtZeroAndNormalSizes() {
        KeyStylePreviewView preview = new KeyStylePreviewView(
                RuntimeEnvironment.getApplication(),
                KeyboardPreferences.STYLE_GBOARD_ROUNDED,
                KeyboardPreferences.THEME_NEO_RGB_LED,
                0,
                KeyboardPreferences.RGB_PALETTE_CYBER_NEO,
                0xFF00E5FF);

        // Zero-dimension draw must return early without throwing on LinearGradient creation.
        preview.layout(0, 0, 0, 0);
        preview.draw(new Canvas());

        // Normal-dimension draw must succeed cleanly.
        preview.measure(
                View.MeasureSpec.makeMeasureSpec(200, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(160, View.MeasureSpec.EXACTLY));
        preview.layout(0, 0, 200, 160);
        preview.draw(new Canvas());
    }

    private static void assertDrawersAttachedOnce(BlackBerryImeService ime) throws Exception {
        ViewGroup root = (ViewGroup) getField(ime, "rootContainer");
        View clipboard = (View) getField(ime, "clipboardDrawerView");
        View emoji = (View) getField(ime, "emojiDrawerView");
        View tools = (View) getField(ime, "toolsPanelView");

        assertNotNull(root);
        assertNotNull(clipboard);
        assertNotNull(emoji);
        assertNotNull(tools);
        assertSame(root, clipboard.getParent());
        assertSame(root, emoji.getParent());
        assertSame(root, tools.getParent());
        assertEquals("clipboardDrawerView count", 1, countChild(root, clipboard));
        assertEquals("emojiDrawerView count", 1, countChild(root, emoji));
        assertEquals("toolsPanelView count", 1, countChild(root, tools));
    }

    private static int countChild(ViewGroup parent, View target) {
        int count = 0;
        for (int i = 0; i < parent.getChildCount(); i++) {
            if (parent.getChildAt(i) == target) count++;
        }
        return count;
    }

    private static void settle(View frame) {
        ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS);
        android.util.DisplayMetrics dm = frame.getResources().getDisplayMetrics();
        frame.measure(
                View.MeasureSpec.makeMeasureSpec(dm.widthPixels, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(dm.heightPixels, View.MeasureSpec.AT_MOST));
        frame.layout(0, 0, dm.widthPixels, frame.getMeasuredHeight());
    }

    private static Object getField(BlackBerryImeService ime, String name) throws Exception {
        Field f = BlackBerryImeService.class.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(ime);
    }
}
