package com.bbgboard.keyboard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/** The emoji, kaomoji and sticker panel: 28% taller than the keys on a phone held upright,
 *  its bottom bar where the keys' bottom row is, and the keyboard itself as it was. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class EmojiPanelHeightTest {

    @Test @Config(qualifiers = "w384dp-h832dp-port-xhdpi") public void phone() throws Exception { all(true); }
    @Test @Config(qualifiers = "w384dp-h607dp-port-xhdpi") public void foldableOutside() throws Exception { all(true); }
    @Test @Config(qualifiers = "w320dp-h533dp-port-xhdpi") public void smallPhone() throws Exception { all(false); }

    private BlackBerryImeService ime;
    private final java.util.Set<Integer> heights = new java.util.TreeSet<>();
    private View frame;

    private Object field(String name) throws Exception {
        Field f = BlackBerryImeService.class.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(ime);
    }

    private Object call(String name) throws Exception {
        Method m = BlackBerryImeService.class.getDeclaredMethod(name);
        m.setAccessible(true);
        return m.invoke(ime);
    }

    private void layout() {
        android.util.DisplayMetrics d = RuntimeEnvironment.getApplication().getResources().getDisplayMetrics();
        frame.measure(View.MeasureSpec.makeMeasureSpec(d.widthPixels, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(d.heightPixels, View.MeasureSpec.AT_MOST));
        frame.layout(0, 0, d.widthPixels, frame.getMeasuredHeight());
    }

    private void all(boolean roomy) throws Exception {
        for (float size : new float[]{0.7f, 0.85f, 1f, KeyboardPreferences.DEFAULT_KEYBOARD_SCALE, 1.3f, 1.45f}) {
            for (int mode = 0; mode < 6; mode++) check(size, mode, roomy);
        }
        assertTrue("the settings reach the keyboard: " + heights, heights.size() >= 12);
    }

    /** mode: 0 plain, 1 number row, 2 one hand, 3 small bar, 4 large bar, 5 room below. */
    private void check(float size, int mode, boolean roomy) throws Exception {
        Context ctx = RuntimeEnvironment.getApplication();
        // What the last panel left waiting runs first, or every panel opened stays in memory.
        if (ime != null) Settle.now(ime);
        KeyboardPreferences p = new KeyboardPreferences(ctx);
        for (String s : new String[]{"", "_land", "_wide", "_wide_land"}) p.setKeyboardScale(s, size);
        p.setEnabledLanguages(Arrays.asList(KeyboardPreferences.LANG_AR));
        p.setNumberRowEnabled(mode == 1);
        p.setOneHandedMode(mode == 2 ? 1 : 0);
        p.setSuggestionBarScale(mode == 3 ? 0.7f : mode == 4 ? 1.25f : 1f);
        p.setBottomSpaceDp(mode == 5 ? 24 : 0);
        // One keyboard for the screen, taking each setting as it does when the settings close.
        if (ime == null) {
            ime = Robolectric.buildService(BlackBerryImeService.class).create().get();
            frame = ime.onCreateInputView();
            Robolectric.buildActivity(Activity.class).setup().get().setContentView(frame,
                    new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));
        }
        ((BlackBerryKeyboardView) field("keyboardView")).reloadAppearanceFromPrefs();
        call("applyOneHandedMode");
        layout();
        layout();
        BlackBerryKeyboardView keys = (BlackBerryKeyboardView) field("keyboardView");
        View root = (View) field("rootContainer"), panel = (View) field("emojiDrawerView"), bar = (View) field("emojiBarView");
        int h = keys.getHeight(), w = keys.getWidth();
        assertEquals(size, keys.userScale(), 0.001f);
        heights.add(h);
        float dp = ctx.getResources().getDisplayMetrics().density;
        int screen = ctx.getResources().getDisplayMetrics().heightPixels;
        String id = "size " + size + " mode " + mode + " keys " + h / dp;

        ime.onToggleEmoji();
        for (String page : new String[]{null, "showKaomojiPanel", "showStickerPanel"}) {
            if (page != null) call(page);
            layout();
            layout();
            String at = id + " page " + page + " panel " + panel.getHeight() / dp;
            float top = 1.28f;
            float ratio = (Float) call("emojiDrawerRatio");
            assertTrue(at, ratio >= top - 0.0501f && ratio <= top + 0.0001f);
            if (size == KeyboardPreferences.DEFAULT_KEYBOARD_SCALE) assertEquals(at, top, ratio, 0.0001f);
            float before = h * (ratio - 0.03f), full = h * ratio;
            // Never shorter than it was, never past 28%, and past what it was only while the app keeps its room.
            assertTrue(at, panel.getHeight() >= Math.min(before, screen) - 1f && panel.getHeight() <= full + 1f);
            assertTrue(at, panel.getHeight() <= before + 1f || screen - panel.getHeight() >= 150f * dp - 1f);
            if (screen - full >= 150f * dp) assertEquals(at, full, panel.getHeight(), 1f);
            if (roomy && size == KeyboardPreferences.DEFAULT_KEYBOARD_SCALE) assertEquals(at, full, panel.getHeight(), 1f);
            assertTrue(at, root.getHeight() <= screen);
            assertEquals(at, w, panel.getWidth());
            // The bottom bar is the keys' bottom row's height, and ends at the panel's end.
            assertEquals(at, keys.getBottomRowHeightPx() + keys.getBelowBottomRowPx(), bar.getHeight(), 1.5f);
            int bottom = bar.getBottom();
            for (View v = (View) bar.getParent(); v != panel; v = (View) v.getParent()) bottom += v.getTop();
            assertEquals(at, panel.getHeight(), bottom, 1f);
        }
        // Back to the keys: the same keyboard.
        panel.setVisibility(View.GONE);
        keys.setVisibility(View.VISIBLE);
        layout();
        assertEquals(id, h, keys.getHeight());
        assertEquals(id, w, keys.getWidth());
    }
}
