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
import org.robolectric.annotation.Config;

/** Autofill chips in the suggestion bar: all of them in view, in the order they were sent. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "ar-w390dp-h800dp-xhdpi")
public class AutofillStripTest {

    private BlackBerryImeService ime;
    private ViewGroup row;

    @Before
    public void setUp() throws Exception {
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
    public void threeChipsAreAllInView() throws Exception {
        for (int bar : new int[]{720, 780, 824}) {   // 360, 390 and 412dp phones
            row.removeAllViews();
            View[] chips = new View[3];
            int w = width(bar, 3);
            for (int i = 0; i < 3; i++) add(chips, i, w);
            layoutStrip(bar);
            assertTrue(chips[0].getLeft() >= 0);
            assertTrue("bar " + bar, chips[2].getRight() <= bar);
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
}
