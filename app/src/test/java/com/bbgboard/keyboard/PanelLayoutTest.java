package com.bbgboard.keyboard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.graphics.RectF;
import android.view.View;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;
import android.widget.ScrollView;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;

/**
 * Every window of the keyboard (the keys, tools, clipboard, emoji, GIF, stickers, text faces and
 * the fields that open over the keys) fits the screen: upright, held sideways, on a large screen
 * and beside a camera cutout, in English and Arabic. Nothing is cut at the screen's or a panel's
 * edge, nothing reaches into the side padding, and on a phone-sized screen held sideways the
 * keyboard takes at most
 * half the screen.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class PanelLayoutTest {

    // A screen's height here is what the keyboard can use: the status bar and the navigation
    // bar are taken off, as on a real phone ("WithBars").

    @Test
    @Config(qualifiers = "w411dp-h891dp-port")
    public void phoneUpright() throws Exception { checkAll(false, 0, 100, 0, -1); }

    @Test
    @Config(qualifiers = "w411dp-h843dp-port")
    public void phoneUprightWithBarsTallestKeyboard() throws Exception { checkAll(false, 0, 127, 0, -1); }

    @Test
    @Config(qualifiers = "w411dp-h843dp-port")
    public void phoneUprightShortestKeyboardMaterial() throws Exception {
        checkAll(false, 0, 62, 0, KeyboardPreferences.STYLE_GBOARD_MATERIAL);
    }

    @Test
    @Config(qualifiers = "w411dp-h843dp-port")
    public void phoneUprightOneHanded() throws Exception { checkAll(true, 0, 100, 1, -1); }

    @Test
    @Config(qualifiers = "w891dp-h411dp-land")
    public void phoneSideways() throws Exception { checkAll(false, 0, 100, 0, -1); }

    @Test
    @Config(qualifiers = "w891dp-h411dp-land")
    public void phoneSidewaysOneHandedSetIsFullWidth() throws Exception { checkAll(false, 0, 100, 1, -1); }

    @Test
    @Config(qualifiers = "w891dp-h411dp-land")
    public void phoneSidewaysArabicBesideCutout() throws Exception { checkAll(true, 35, 100, 0, -1); }

    @Test
    @Config(qualifiers = "w891dp-h363dp-land")
    public void phoneSidewaysWithBarsTallestKeyboard() throws Exception {
        checkAll(false, 35, 127, 0, KeyboardPreferences.STYLE_GBOARD_MATERIAL);
    }

    @Test
    @Config(qualifiers = "w360dp-h592dp-port")
    public void smallPhoneUprightWithBarsTallestKeyboard() throws Exception { checkAll(true, 0, 127, 0, -1); }

    @Test
    @Config(qualifiers = "w640dp-h312dp-land")
    public void smallPhoneSidewaysWithBarsTallestKeyboard() throws Exception { checkAll(false, 24, 127, 0, -1); }

    @Test
    @Config(qualifiers = "w411dp-h864dp-port")
    public void coverScreenUprightWithBars() throws Exception { checkAll(true, 0, 100, 0, KeyboardPreferences.STYLE_GBOARD_MATERIAL); }

    @Test
    @Config(qualifiers = "w960dp-h367dp-land")
    public void coverScreenSidewaysWithBarsBesideCutout() throws Exception {
        checkAll(true, 35, 100, 0, KeyboardPreferences.STYLE_GBOARD_MATERIAL);
    }

    @Test
    @Config(qualifiers = "w960dp-h367dp-land")
    public void coverScreenSidewaysWithBarsTallestKeyboard() throws Exception { checkAll(false, 35, 127, 0, -1); }

    @Test
    @Config(qualifiers = "w673dp-h841dp-port")
    public void foldableUpright() throws Exception { checkAll(true, 0, 100, 0, -1); }

    @Test
    @Config(qualifiers = "w673dp-h793dp-port")
    public void foldableUprightWithBarsTallestKeyboard() throws Exception { checkAll(false, 0, 127, 0, -1); }

    @Test
    @Config(qualifiers = "w900dp-h673dp-land")
    public void foldableSidewaysBesideCutout() throws Exception { checkAll(true, 35, 100, 0, -1); }

    @Test
    @Config(qualifiers = "w900dp-h625dp-land")
    public void foldableSidewaysWithBarsTallestKeyboard() throws Exception {
        checkAll(false, 35, 127, 0, KeyboardPreferences.STYLE_GBOARD_MATERIAL);
    }

    /** The two buttons beside the keys (other side, full width) stay at the same place beside every
     *  window, and the window open follows them: over to the other side, then to the full width. */
    @Test
    @Config(qualifiers = "w411dp-h843dp-port")
    public void oneHandedButtonsWorkBesideEveryWindow() throws Exception { checkOneHandedButtons(100); }

    @Test
    @Config(qualifiers = "w360dp-h592dp-port")
    public void oneHandedButtonsWorkOnASmallPhone() throws Exception {
        checkOneHandedButtons(62);
        checkOneHandedButtons(127);
    }

    private void checkOneHandedButtons(int heightPct) throws Exception {
        List<String> windows = new ArrayList<>(java.util.Arrays.asList(
                "keys", "tools", "clipboard", "text editing", "emoji", "emoji search", "text faces", "stickers"));
        if (BuildConfig.GIF_ENABLED) windows.add("GIF");
        for (String window : windows) {
            BlackBerryImeService first = Robolectric.buildService(BlackBerryImeService.class).create().get();
            KeyboardPreferences prefs = new KeyboardPreferences(first);
            prefs.setKeyboardScale(heightPct / 100f * KeyboardPreferences.DEFAULT_KEYBOARD_SCALE);
            prefs.setOneHandedMode(1);
            ime = Robolectric.buildService(BlackBerryImeService.class).create().get();
            frame = ime.onCreateInputView();
            settle();
            float above = frame.getHeight() - middle("oneHandedSwitchBtn");
            open(window);
            settle();
            View root = (View) get("rootContainer");
            for (int side = 1; side <= 2; side++) {
                check(window + " one-handed " + side);
                for (String b : new String[]{"oneHandedSwitchBtn", "oneHandedRestoreBtn"}) {
                    View btn = (View) get(b);
                    assertEquals(window + " " + b, View.VISIBLE, btn.getVisibility());
                    float left = offset(btn)[0];
                    float mid = left + btn.getWidth() / 2f;
                    assertTrue(window + " " + b + " on the free side", side == 1 ? mid > root.getWidth() * 0.87f : mid < root.getWidth() * 0.13f + 1);
                }
                assertEquals(window + ": the buttons stay in place", above, frame.getHeight() - middle("oneHandedSwitchBtn"), 1.5f);
                if (side == 1) {
                    ((View) get("oneHandedSwitchBtn")).performClick();
                    settle();
                }
            }
            ((View) get("oneHandedRestoreBtn")).performClick();
            settle();
            check(window + " full width again");
            assertEquals(window, View.GONE, ((View) get("oneHandedSwitchBtn")).getVisibility());
            int restored = frame.getHeight();
            // As tall as when the same window opens at full width.
            call("showKeyboardMain");
            settle();
            open(window);
            settle();
            assertEquals(window + ": height", frame.getHeight(), restored, 1.5f);
        }
        assertTrue(String.join("\n", problems), problems.isEmpty());
    }

    private void open(String window) throws Exception {
        switch (window) {
            case "tools": call("showToolsPanel"); break;
            case "clipboard": ime.onToggleClipboardMenu(); break;
            case "text editing":
                ime.onToggleClipboardMenu();
                Method edit = BlackBerryImeService.class.getDeclaredMethod("showTextEditPanel", boolean.class);
                edit.setAccessible(true);
                edit.invoke(ime, true);
                break;
            case "emoji": ime.onToggleEmoji(); break;
            case "emoji search": ime.onToggleEmoji(); call("openEmojiSearchKeyboard"); break;
            case "text faces": ime.onToggleEmoji(); call("showKaomojiPanel"); break;
            case "stickers": ime.onToggleEmoji(); call("showStickerPanel"); break;
            case "GIF": ime.onToggleEmoji(); call("showGifPanel"); break;
            default: break;
        }
    }

    private float middle(String button) throws Exception {
        View b = (View) get(button);
        return offset(b)[1] + b.getTranslationY() + b.getHeight() / 2f;
    }

    private BlackBerryImeService ime;
    private View frame;
    private final List<String> problems = new ArrayList<>();

    /** heightPct: the keyboard height setting (62 to 127%); oneHanded: 0 off, 1 or 2 a side;
     *  style: a key style, or -1 for the default. */
    private void checkAll(boolean arabic, int cutoutDp, int heightPct, int oneHanded, int style) throws Exception {
        BlackBerryImeService first = Robolectric.buildService(BlackBerryImeService.class).create().get();
        KeyboardPreferences prefs = new KeyboardPreferences(first);
        prefs.setKeyboardScale(heightPct / 100f * KeyboardPreferences.DEFAULT_KEYBOARD_SCALE);
        prefs.setOneHandedMode(oneHanded);
        if (style >= 0) prefs.setKeyboardStyle(style);
        ime = Robolectric.buildService(BlackBerryImeService.class).create().get();
        frame = ime.onCreateInputView();
        if (arabic) {
            Object kv = get("keyboardView");
            Method set = BlackBerryKeyboardView.class.getDeclaredMethod("setCurrentLanguage", String.class);
            set.setAccessible(true);
            set.invoke(kv, KeyboardPreferences.LANG_AR);
            ime.onLanguageChanged(true);
        }
        if (cutoutDp > 0) {
            View root = (View) get("rootContainer");
            int pad = Math.round(cutoutDp * root.getResources().getDisplayMetrics().density);
            root.setPadding(pad, root.getPaddingTop(), pad, root.getPaddingBottom());
            // As the window's insets do on a phone: the keys are laid out again inside it.
            call("applyOneHandedMode");
        }
        settle();

        check("keys");
        View kv = (View) get("keyboardView");
        android.util.DisplayMetrics dm = kv.getResources().getDisplayMetrics();
        boolean phoneSideways = dm.widthPixels > dm.heightPixels
                && kv.getResources().getConfiguration().smallestScreenWidthDp < 600;
        if (phoneSideways && kv.getHeight() > dm.heightPixels / 2 + 1) {
            problems.add("keys: the keyboard takes " + kv.getHeight() + "px of a " + dm.heightPixels
                    + "px screen on its side (at most half)");
        }
        // One-handed mode is for a phone held upright: on its side the keys use the full width.
        View rootView = (View) get("rootContainer");
        int contentW = rootView.getWidth() - rootView.getPaddingLeft() - rootView.getPaddingRight();
        if (phoneSideways && Math.abs(kv.getWidth() - contentW) > 1) {
            problems.add("keys: " + kv.getWidth() + "px wide of " + contentW + "px on its side (one-handed mode is upright only)");
        }
        call("showToolsPanel");
        check("tools");
        call("showKeyboardMain");
        ime.onToggleClipboardMenu();
        check("clipboard");
        call("showKeyboardMain");
        ime.onToggleEmoji();
        check("emoji");
        call("openEmojiSearchKeyboard");
        check("emoji search");
        call("showKeyboardMain");
        ime.onToggleEmoji();
        call("showKaomojiPanel");
        check("text faces");
        call("showStickerPanel");
        check("stickers");
        if (BuildConfig.GIF_ENABLED) {
            Method section = BlackBerryImeService.class.getDeclaredMethod("setStickerSection", boolean.class);
            section.setAccessible(true);
            section.invoke(ime, false);
            check("my stickers");
            section.invoke(ime, true);
            set("klipyStickerSearchMode", true);
            call("applySearchBarMode");
            call("openGifSearchKeyboard");
            check("KLIPY sticker search");
            call("showKeyboardMain");
            ime.onToggleEmoji();
            call("showStickerPanel");
        }
        call("openStickerMaker");
        check("sticker maker");
        call("showKeyboardMain");
        if (BuildConfig.GIF_ENABLED) {
            ime.onToggleEmoji();
            call("showGifPanel");
            check("GIF");
            call("openGifSearchKeyboard");
            check("GIF search");
            call("showKeyboardMain");
        }
        assertTrue(String.join("\n", problems), problems.isEmpty());
    }

    private void check(String panel) {
        settle();
        View root = (View) getQuiet("rootContainer");
        float rootLeft = offset(root)[0];
        float contentLeft = rootLeft + root.getPaddingLeft();
        float contentRight = rootLeft + root.getWidth() - root.getPaddingRight();
        walk(frame, new RectF(0, 0, frame.getWidth(), frame.getHeight()), false, false,
                panel, contentLeft, contentRight, root);
    }

    /** Looks at every view on screen: one partly hidden by its parent or the window is cut. */
    private void walk(View v, RectF clip, boolean inVScroll, boolean inHScroll, String panel,
                      float contentLeft, float contentRight, View root) {
        if (v.getVisibility() != View.VISIBLE || v.getWidth() <= 0 || v.getHeight() <= 0) return;
        float[] o = offset(v);
        RectF r = new RectF(o[0], o[1], o[0] + v.getWidth(), o[1] + v.getHeight());
        RectF seen = new RectF(r);
        if (!seen.intersect(clip)) return;   // off screen: another page, or scrolled away
        boolean insideRoot = isInside(v, root) && v != root;
        // Only what draws something counts: a plain row of buttons is judged by its buttons.
        // The tools pager's strip of pages is wider than the screen on purpose; its pages are judged.
        boolean draws = !(v instanceof ViewGroup) || v.getBackground() != null;
        boolean pagerStrip = v.getParent() != null && v.getParent().getClass().getSimpleName().equals("ToolsPager");
        if (insideRoot && draws && !pagerStrip && v.getAlpha() > 0f) {
            float slack = 1.5f;
            boolean cutX = !inHScroll && (seen.left > r.left + slack || seen.right < r.right - slack);
            boolean cutY = !inVScroll && (seen.top > r.top + slack || seen.bottom < r.bottom - slack);
            boolean inPadding = !inHScroll && (r.left < contentLeft - slack || r.right > contentRight + slack);
            // Sticking out of a parent that doesn't clip is a cut too: it runs under its neighbors.
            boolean overflow = false;
            if (!inHScroll && v.getParent() instanceof ViewGroup && v.getParent() != root) {
                View p = (View) v.getParent();
                float[] po = offset(p);
                overflow = r.left < po[0] - slack || r.right > po[0] + p.getWidth() + slack;
            }
            if (cutX || cutY || inPadding || overflow) {
                problems.add(String.format("%s: %s at %s, shown %s%s%s", panel, name(v), r.toShortString(),
                        seen.toShortString(), inPadding ? " (in the side padding)" : "",
                        overflow ? " (outside its row)" : ""));
                return;   // its children would only repeat it
            }
        }
        if (!(v instanceof ViewGroup)) return;
        ViewGroup g = (ViewGroup) v;
        RectF childClip = new RectF(clip);
        if (g.getClipChildren() && g != root && !childClip.intersect(r)) return;
        boolean vs = inVScroll || v instanceof ScrollView || v.canScrollVertically(1) || v.canScrollVertically(-1);
        // A scrolling row may show part of its next item; the tools pager turns whole pages, so
        // its pages must line up with the screen and are judged like everything else.
        boolean pager = v.getClass().getSimpleName().equals("ToolsPager");
        boolean hs = inHScroll || (!pager && (v instanceof HorizontalScrollView
                || v.canScrollHorizontally(1) || v.canScrollHorizontally(-1)));
        for (int i = 0; i < g.getChildCount(); i++) {
            walk(g.getChildAt(i), childClip, vs, hs, panel, contentLeft, contentRight, root);
        }
    }

    private static boolean isInside(View v, View root) {
        for (View c = v; c != null; c = c.getParent() instanceof View ? (View) c.getParent() : null) {
            if (c == root) return true;
        }
        return false;
    }

    private float[] offset(View v) {
        float x = 0, y = 0;
        for (View c = v; c != null && c != frame; ) {
            x += c.getLeft();
            y += c.getTop();
            if (!(c.getParent() instanceof View)) break;
            View p = (View) c.getParent();
            x -= p.getScrollX();
            y -= p.getScrollY();
            c = p;
        }
        return new float[]{x, y};
    }

    private static String name(View v) {
        CharSequence d = v.getContentDescription();
        String text = v instanceof android.widget.TextView ? String.valueOf(((android.widget.TextView) v).getText()) : null;
        return v.getClass().getSimpleName() + (d != null ? " \"" + d + "\"" : text != null && !text.isEmpty() ? " \"" + text + "\"" : "");
    }

    private void settle() {
        android.util.DisplayMetrics dm = frame.getResources().getDisplayMetrics();
        for (int i = 0; i < 3; i++) {
            ShadowLooper.idleMainLooper(2, java.util.concurrent.TimeUnit.SECONDS);
            frame.measure(View.MeasureSpec.makeMeasureSpec(dm.widthPixels, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(dm.heightPixels, View.MeasureSpec.AT_MOST));
            frame.layout(0, 0, dm.widthPixels, frame.getMeasuredHeight());
        }
    }

    private Object get(String field) throws Exception {
        Field f = BlackBerryImeService.class.getDeclaredField(field);
        f.setAccessible(true);
        return f.get(ime);
    }

    private Object getQuiet(String field) {
        try { return get(field); } catch (Exception e) { throw new RuntimeException(e); }
    }

    private void set(String field, Object value) throws Exception {
        Field f = BlackBerryImeService.class.getDeclaredField(field);
        f.setAccessible(true);
        f.set(ime, value);
    }

    private void call(String method) throws Exception {
        Method m = BlackBerryImeService.class.getDeclaredMethod(method);
        m.setAccessible(true);
        m.invoke(ime);
    }
}
