package com.bbgboard.keyboard;

import static org.junit.Assert.assertTrue;

import android.graphics.Rect;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ServiceController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;

/**
 * The menu of a clipboard card (Expand, Pin, Delete) is whole on the keyboard and never covers its
 * card, for every card, at the smallest and the largest keyboard, upright, on its side, one-handed
 * and on a foldable's two screens.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class ClipMenuPlaceTest {

    private static final float SMALLEST = 0.64f, LARGEST = 1.45f;

    @Test @Config(qualifiers = "w411dp-h843dp-port") public void phone() throws Exception { all(0); }
    @Test @Config(qualifiers = "w411dp-h843dp-port") public void phoneOneHandedLeft() throws Exception { all(1); }
    @Test @Config(qualifiers = "w411dp-h843dp-port") public void phoneOneHandedRight() throws Exception { all(2); }
    @Test @Config(qualifiers = "w360dp-h592dp-port") public void smallPhone() throws Exception { all(0); }
    @Test @Config(qualifiers = "w360dp-h592dp-port") public void smallPhoneOneHanded() throws Exception { all(1); }
    @Test @Config(qualifiers = "w891dp-h363dp-land") public void phoneSideways() throws Exception { all(0); }
    @Test @Config(qualifiers = "w640dp-h312dp-land") public void smallPhoneSideways() throws Exception { all(0); }
    @Test @Config(qualifiers = "w960dp-h367dp-land") public void coverScreenSideways() throws Exception { all(0); }
    @Test @Config(qualifiers = "w673dp-h793dp-port") public void foldable() throws Exception { all(0); }
    @Test @Config(qualifiers = "w900dp-h625dp-land") public void foldableSideways() throws Exception { all(0); }

    private BlackBerryImeService ime;
    private View frame;
    private final List<String> problems = new ArrayList<>();

    private void all(int oneHanded) throws Exception {
        for (float scale : new float[]{SMALLEST, KeyboardPreferences.DEFAULT_KEYBOARD_SCALE, LARGEST}) {
            for (boolean arabic : new boolean[]{true, false}) check(oneHanded, scale, arabic);
        }
        assertTrue(String.join("\n", problems), problems.isEmpty());
    }

    private void check(int oneHanded, float scale, boolean arabic) throws Exception {
        KeyboardPreferences prefs = new KeyboardPreferences(RuntimeEnvironment.getApplication());
        for (String mode : new String[]{"", "_land", "_wide", "_wide_land"}) prefs.setKeyboardScale(mode, scale);
        prefs.setOneHandedMode(oneHanded);
        ClipboardRepository clips = new ClipboardRepository(RuntimeEnvironment.getApplication());
        for (int i = 0; i < 9; i++) {
            clips.addClip(i % 3 == 2 ? "short " + i : "A long copied text number " + i
                    + " that does not fit in the two lines of its card, so the menu also offers Expand and is "
                    + "taller, on a phone, on its side and on the wide screen of a foldable phone as well, "
                    + "where one line holds far more words than on a phone held upright", i == 0);
        }
        ServiceController<BlackBerryImeService> service = Robolectric.buildService(BlackBerryImeService.class).create();
        ime = service.get();
        frame = ime.onCreateInputView();
        if (arabic) {
            Method set = BlackBerryKeyboardView.class.getDeclaredMethod("setCurrentLanguage", String.class);
            set.setAccessible(true);
            set.invoke(get("keyboardView"), KeyboardPreferences.LANG_AR);
            ime.onLanguageChanged(true);
        }
        settle();
        Method openClip = BlackBerryImeService.class.getDeclaredMethod("openClipboardDrawer");
        openClip.setAccessible(true);
        openClip.invoke(ime);
        settle();
        String where = "scale " + scale + (arabic ? " ar" : " en") + (oneHanded > 0 ? " one-handed " + oneHanded : "");
        ScrollView scroll = (ScrollView) get("clipScroll");
        for (int y : new int[]{0, 40, 90, 10000}) {
            scroll.scrollTo(0, y);
            for (LinearLayout card : cards()) menuOf(card, scroll, where + " scrolled " + y);
        }
        service.destroy();   // or every keyboard opened here stays in memory
    }

    private void menuOf(LinearLayout card, ScrollView scroll, String where) throws Exception {
        Rect c = place(card), list = place(scroll);
        // Only a card that is really on screen can be pressed.
        if (Math.min(c.bottom, list.bottom) - Math.max(c.top, list.top) < card.getHeight() / 2) return;
        card.getChildAt(0).performLongClick();
        settle();
        FrameLayout overlay = (FrameLayout) get("activeClipMenuOverlay");
        View root = (View) get("rootContainer");
        LinearLayout menu = (LinearLayout) overlay.getChildAt(0);
        Rect m = place(menu), r = place(root);
        String what = where + ", card " + c + " menu " + m + " keyboard " + r + ": ";
        if (!r.contains(m)) problems.add(what + "the menu is cut");
        if (Rect.intersects(m, c)) problems.add(what + "the menu covers its card");
        for (int i = 0; i < menu.getChildCount(); i += 2) {
            ViewGroup item = (ViewGroup) menu.getChildAt(i);
            TextView label = (TextView) item.getChildAt(1);
            if (label.getLineCount() > 1 || label.getHeight() < label.getLayout().getHeight()) {
                problems.add(what + "\"" + label.getText() + "\" is cut");
            }
        }
        Method dismiss = BlackBerryImeService.class.getDeclaredMethod("dismissClipMenu");
        dismiss.setAccessible(true);
        dismiss.invoke(ime);
        settle();
    }

    private List<LinearLayout> cards() throws Exception {
        ViewGroup list = (ViewGroup) get("clipsListContainer");
        List<LinearLayout> out = new ArrayList<>();
        for (int s = 0; s < list.getChildCount(); s++) {
            View section = list.getChildAt(s);
            if (!(section instanceof LinearLayout)) continue;
            ViewGroup cols = (ViewGroup) section;
            for (int i = 0; i < cols.getChildCount(); i++) {
                ViewGroup col = (ViewGroup) cols.getChildAt(i);
                for (int j = 0; j < col.getChildCount(); j++) {
                    View card = col.getChildAt(j);
                    if (card instanceof LinearLayout) out.add((LinearLayout) card);
                }
            }
        }
        return out;
    }

    /** Where a view is in the keyboard's window. */
    private Rect place(View v) {
        Rect r = new Rect(0, 0, v.getWidth(), v.getHeight());
        ((ViewGroup) frame).offsetDescendantRectToMyCoords(v, r);
        return r;
    }

    private void settle() {
        android.util.DisplayMetrics dm = frame.getResources().getDisplayMetrics();
        for (int i = 0; i < 2; i++) {
            ShadowLooper.idleMainLooper(1, java.util.concurrent.TimeUnit.SECONDS);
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
}
