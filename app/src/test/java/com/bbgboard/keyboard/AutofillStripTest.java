package com.bbgboard.keyboard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/** Autofill chips in the suggestion bar: all of them in view, in the order they were sent. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "ar-w390dp-h800dp-xhdpi")
public class AutofillStripTest {

    private BlackBerryImeService ime;
    private ViewGroup row;

    @Before
    public void setUp() throws Exception {
        new KeyboardPreferences(RuntimeEnvironment.getApplication()).setQuickEmojiStripEnabled(false);
        ime = Robolectric.buildService(BlackBerryImeService.class).create().get();
        ime.onCreateInputView();
        call("ensureInlineStrip", new Class<?>[0]);
        row = (ViewGroup) field("inlineStripRow");
    }

    private Object field(String name) throws Exception {
        Field f = BlackBerryImeService.class.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(ime);
    }

    private Object call(String name, Class<?>[] types, Object... args) throws Exception {
        Method m = BlackBerryImeService.class.getDeclaredMethod(name, types);
        m.setAccessible(true);
        return m.invoke(ime, args);
    }

    private int width(int bar, int count) throws Exception {
        return (Integer) call("inlineChipWidth", new Class<?>[]{int.class, int.class}, bar, count);
    }

    private void add(View[] chips, int slot, int w) throws Exception {
        call("addInlineChip", new Class<?>[]{View[].class, int.class, View.class, int.class, int.class},
                chips, slot, new View(ime), w, 60);
    }

    private void layoutStrip(int barWidth) throws Exception {
        FrameLayout strip = (FrameLayout) field("inlineStrip");
        strip.setVisibility(View.VISIBLE);
        strip.measure(View.MeasureSpec.makeMeasureSpec(barWidth, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(88, View.MeasureSpec.EXACTLY));
        strip.layout(0, 0, barWidth, 88);
    }

    @Test
    public void chipsKeepTheirOrderWhicheverIsReadyFirst() throws Exception {
        View[] chips = new View[3];
        add(chips, 2, 160);   // the "Passwords" button is ready before the logins
        add(chips, 0, 200);
        add(chips, 1, 200);
        for (int i = 0; i < 3; i++) assertSame(chips[i], row.getChildAt(i));
    }

    @Test
    public void theToolsButtonAndTheMicStayClear() throws Exception {
        BlackBerryKeyboardView kv = (BlackBerryKeyboardView) field("keyboardView");
        for (int bar : new int[]{720, 780, 824}) {   // 360, 390 and 412dp phones
            kv.measure(View.MeasureSpec.makeMeasureSpec(bar, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(1200, View.MeasureSpec.AT_MOST));
            kv.layout(0, 0, bar, kv.getMeasuredHeight());
            for (int count = 1; count <= 6; count++) {
                row.removeAllViews();
                View[] chips = new View[count];
                int w = width(Math.round(kv.stripToolsRight(bar) - kv.stripToolsLeft(bar)), count);
                for (int i = 0; i < count; i++) add(chips, i, w);
                call("updateInlineStripVisibility", new Class<?>[0]);
                FrameLayout strip = (FrameLayout) field("inlineStrip");
                strip.setPadding(Math.round(kv.stripToolsLeft(bar)), 4, bar - Math.round(kv.stripToolsRight(bar)), 4);
                layoutStrip(bar);
                View scroll = (View) field("inlineStripScroll");
                assertTrue(scroll.getLeft() >= Math.round(kv.stripToolsLeft(bar)) && scroll.getRight() <= Math.round(kv.stripToolsRight(bar)));
                if (count <= 2) {
                    assertTrue(chips[0].getLeft() >= 0);
                    assertTrue("bar " + bar + " chips " + count, chips[count - 1].getRight() <= scroll.getWidth());
                }
                // Chips draw above the keyboard: what is past the strip is clipped, at any scroll.
                for (int x : new int[]{0, 60, 5000}) {
                    scroll.scrollTo(x, 0);
                    for (View chip : chips) {
                        android.graphics.Rect c = chip.getClipBounds();
                        assertTrue(c.isEmpty() || (chip.getLeft() + c.left >= scroll.getScrollX()
                                && chip.getLeft() + c.right <= scroll.getScrollX() + scroll.getWidth()));
                    }
                }
            }
        }
    }

    @Test
    public void withTooManyChipsTheFirstIsInViewAndTheRestScroll() throws Exception {
        View[] chips = new View[6];
        int w = width(780, 6);
        for (int i = 0; i < 6; i++) add(chips, i, w);
        layoutStrip(780);
        View scroll = (View) field("inlineStripScroll");
        assertEquals(0, scroll.getScrollX());
        assertTrue(chips[0].getLeft() >= 0 && chips[0].getRight() <= 780);
        assertTrue(scroll.canScrollHorizontally(1));
    }

    @Test
    public void oneOrTwoChipsKeepTheirSize() throws Exception {
        assertEquals(320, width(780, 1));
        assertEquals(320, width(780, 2));
    }

    /** A tap on the tools button goes past the chips and opens the tools. */
    @Test
    public void theToolsButtonWorksBesideTheChips() throws Exception {
        BlackBerryKeyboardView kv = (BlackBerryKeyboardView) field("keyboardView");
        ViewGroup root = (ViewGroup) field("rootContainer");
        root.measure(View.MeasureSpec.makeMeasureSpec(780, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(1200, View.MeasureSpec.AT_MOST));
        root.layout(0, 0, 780, root.getMeasuredHeight());
        FrameLayout strip = (FrameLayout) field("inlineStrip");
        strip.setPadding(Math.round(kv.stripToolsLeft(780)), 4, 780 - Math.round(kv.stripToolsRight(780)), 4);
        add(new View[1], 0, 320);
        layoutStrip(780);
        float x = kv.stripToolsLeft(780) / 2f, y = kv.getSuggestionBarHeightPx() / 2f;
        for (int action : new int[]{android.view.MotionEvent.ACTION_DOWN, android.view.MotionEvent.ACTION_UP}) {
            long now = android.os.SystemClock.uptimeMillis();
            root.dispatchTouchEvent(android.view.MotionEvent.obtain(now, now, action, x, y, 0));
        }
        assertEquals(View.VISIBLE, ((View) field("toolsPanelView")).getVisibility());
    }

    private void answer(String field) throws Exception {
        android.view.inputmethod.EditorInfo ei = new android.view.inputmethod.EditorInfo();
        ei.packageName = "app";
        ei.fieldId = field.hashCode();
        Field f = android.inputmethodservice.InputMethodService.class.getDeclaredField("mInputEditorInfo");
        f.setAccessible(true);
        f.set(ime, ei);
        java.lang.reflect.Constructor<?> c = android.view.inputmethod.InlineSuggestionsResponse.class
                .getDeclaredConstructor(java.util.List.class);
        c.setAccessible(true);
        ime.onInlineSuggestionsResponse((android.view.inputmethod.InlineSuggestionsResponse) c.newInstance(new java.util.ArrayList<>()));
    }

    /** The service answers after each letter: the chips don't go and come back in the same field. */
    @Test
    public void chipsStayWhileTheFieldIsAnsweredAgain() throws Exception {
        org.robolectric.shadows.ShadowLooper main = org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper());
        answer("name");
        add(new View[1], 0, 320);
        answer("name");
        assertEquals(1, row.getChildCount());
        main.idleFor(100, java.util.concurrent.TimeUnit.MILLISECONDS);
        answer("name");
        main.idleFor(150, java.util.concurrent.TimeUnit.MILLISECONDS);
        assertEquals(1, row.getChildCount());
        main.idleFor(100, java.util.concurrent.TimeUnit.MILLISECONDS);
        assertEquals("nothing left to offer", 0, row.getChildCount());
        add(new View[1], 0, 320);
        answer("another field");
        assertEquals("never shown in another field", 0, row.getChildCount());
    }
}
