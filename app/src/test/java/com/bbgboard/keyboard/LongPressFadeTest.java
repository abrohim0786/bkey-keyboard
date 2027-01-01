package com.bbgboard.keyboard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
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

/** While the long-press options are open the whole keyboard fades into its background, the options
 *  do not, and it is as before once they close: every theme, key shape, size and screen. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34)
public class LongPressFadeTest {

    @Test @Config(qualifiers = "w384dp-h832dp-port-xhdpi") public void phone() throws Exception {
        for (int theme = 0; theme <= 9; theme++) {
            if (theme == KeyboardPreferences.THEME_NEO_RGB_LED) continue; // animated RGB glow shifts between frames
            check(theme, KeyboardPreferences.STYLE_GBOARD_MATERIAL, 0, KeyboardPreferences.DEFAULT_KEYBOARD_SCALE);
        }
        for (int style = 0; style <= 10; style++) check(KeyboardPreferences.THEME_GBOARD_WHITE, style, 0, KeyboardPreferences.DEFAULT_KEYBOARD_SCALE);
        for (int mode = 0; mode < 5; mode++) for (float size : new float[]{0.64f, 1.45f}) {
            check(KeyboardPreferences.THEME_BLACKBERRY_DARK, KeyboardPreferences.STYLE_GBOARD_MATERIAL, mode, size);
        }
    }

    @Test @Config(qualifiers = "w320dp-h592dp-port-xhdpi") public void smallPhone() throws Exception { some(); }
    @Test @Config(qualifiers = "w832dp-h384dp-land-xhdpi") public void sideways() throws Exception { some(); }
    @Test @Config(qualifiers = "w673dp-h793dp-port-xhdpi") public void foldable() throws Exception { some(); }
    @Test @Config(qualifiers = "w900dp-h625dp-land-xhdpi") public void foldableSideways() throws Exception { some(); }

    private void some() throws Exception {
        for (int theme : new int[]{KeyboardPreferences.THEME_GBOARD_WHITE, KeyboardPreferences.THEME_GRADIENT}) {
            for (int mode = 0; mode < 2; mode++) check(theme, KeyboardPreferences.STYLE_GBOARD_MATERIAL, mode, KeyboardPreferences.DEFAULT_KEYBOARD_SCALE);
        }
    }

    private static Field field(String name) throws Exception {
        Field f = BlackBerryKeyboardView.class.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    private static Bitmap draw(BlackBerryKeyboardView v) {
        Bitmap b = Bitmap.createBitmap(v.getWidth(), v.getHeight(), Bitmap.Config.ARGB_8888);
        v.draw(new Canvas(b));
        return b;
    }

    /** mode: 0 letters, 1 number row, 2 small bar, 3 large bar, 4 room below the keyboard. */
    @SuppressWarnings("unchecked")
    private void check(int theme, int style, int mode, float size) throws Exception {
        Context ctx = RuntimeEnvironment.getApplication();
        KeyboardPreferences p = new KeyboardPreferences(ctx);
        for (String s : new String[]{"", "_land", "_wide", "_wide_land"}) p.setKeyboardScale(s, size);
        p.setVoiceButtonEnabled(false);   // its waves move from one drawing to the next
        p.setThemeMode(theme);
        p.setKeyboardStyle(style);
        p.setNumberRowEnabled(mode == 1);
        p.setSuggestionBarScale(mode == 2 ? 0.7f : mode == 3 ? 1.25f : 1f);
        p.setBottomSpaceDp(mode == 4 ? 24 : 0);
        p.setEnabledLanguages(Arrays.asList(KeyboardPreferences.LANG_AR));
        BlackBerryKeyboardView v = new BlackBerryKeyboardView(ctx, p, new SoundController(ctx, p));
        v.switchToLanguage(KeyboardPreferences.LANG_AR);
        int w = ctx.getResources().getDisplayMetrics().widthPixels;
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(3000, View.MeasureSpec.AT_MOST));
        v.layout(0, 0, w, v.getMeasuredHeight());
        Bitmap before = draw(v);
        Bitmap shell = Bitmap.createBitmap(w, v.getHeight(), Bitmap.Config.ARGB_8888);
        Method m = BlackBerryKeyboardView.class.getDeclaredMethod("drawShellBackground", Canvas.class);
        m.setAccessible(true);
        m.invoke(v, new Canvas(shell));

        BlackBerryKeyboardView.KeyDef alef = null;
        for (List<BlackBerryKeyboardView.KeyDef> row : (List<List<BlackBerryKeyboardView.KeyDef>>) field("rows").get(v)) {
            for (BlackBerryKeyboardView.KeyDef k : row) if ("\u0627".equals(k.main)) alef = k;
        }
        field("startX").set(v, alef.rect.centerX());
        Method open = BlackBerryKeyboardView.class.getDeclaredMethod("openLongPressPopupForKey", BlackBerryKeyboardView.KeyDef.class);
        open.setAccessible(true);
        open.invoke(v, alef);
        Bitmap opened = draw(v);
        RectF box = new RectF((RectF) field("longPressPopupBoxRect").get(v));
        String where = "theme " + theme + " style " + style + " mode " + mode + " size " + size;
        // The options are drawn as they are on their own.
        assertTrue(where, !box.isEmpty());
        int cardColor = ((android.graphics.Paint) field("popupCardBgPaint").get(v)).getColor();
        if (Color.alpha(cardColor) == 255) {
            assertEquals(where + " card", cardColor, opened.getPixel(Math.round(box.left + 8), Math.round(box.centerY())));
        }
        box.inset(-4f, -4f);
        for (int y = 0; y < v.getHeight(); y += 3) for (int x = 0; x < w; x += 3) {
            if (box.contains(x, y)) continue;
            int a = before.getPixel(x, y), s = shell.getPixel(x, y), o = opened.getPixel(x, y);
            String at = where + " at " + x + "," + y;
            assertEquals(at, Color.red(a) * 0.55f + Color.red(s) * 0.45f, Color.red(o), 3f);
            assertEquals(at, Color.green(a) * 0.55f + Color.green(s) * 0.45f, Color.green(o), 3f);
            assertEquals(at, Color.blue(a) * 0.55f + Color.blue(s) * 0.45f, Color.blue(o), 3f);
        }
        v.dismissFlyingPopup();
        assertTrue(where + " after", draw(v).sameAs(before));
    }
}
