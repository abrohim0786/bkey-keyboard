package com.bbgboard.keyboard;

import static org.junit.Assert.assertEquals;

import android.app.Activity;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;

/** The space bar: a tap held a little long is a space like a short one; only a slide moves the cursor. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "w390dp-h844dp-xxhdpi")
public class SpaceHoldTest {

    private final StringBuilder did = new StringBuilder();
    private BlackBerryKeyboardView v;
    private float x, y, dp;
    private long down;

    @Before
    @SuppressWarnings("unchecked")
    public void setUp() throws Exception {
        Activity a = Robolectric.buildActivity(Activity.class).setup().get();
        KeyboardPreferences prefs = new KeyboardPreferences(a);
        prefs.setEnabledLanguages(Arrays.asList("en", "ar"));
        v = new BlackBerryKeyboardView(a, prefs, new SoundController(a, prefs));
        dp = a.getResources().getDisplayMetrics().density;
        v.measure(View.MeasureSpec.makeMeasureSpec(Math.round(390 * dp), View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.AT_MOST));
        v.layout(0, 0, v.getMeasuredWidth(), v.getMeasuredHeight());
        v.setKeyboardActionListener((BlackBerryKeyboardView.KeyboardActionListener) Proxy.newProxyInstance(
                getClass().getClassLoader(), new Class[]{BlackBerryKeyboardView.KeyboardActionListener.class},
                (proxy, m, args) -> {
                    if (m.getName().equals("onCharacterTyped")) did.append('[').append(args[0]).append(']');
                    if (m.getName().equals("onCursorStep")) did.append((Boolean) args[0] ? '>' : '<');
                    if (m.getName().equals("onShowKeyboardPicker")) did.append("picker");
                    return m.getReturnType() == boolean.class ? false : null;
                }));
        Field rows = BlackBerryKeyboardView.class.getDeclaredField("rows");
        rows.setAccessible(true);
        for (List<BlackBerryKeyboardView.KeyDef> row : (List<List<BlackBerryKeyboardView.KeyDef>>) rows.get(v)) {
            for (BlackBerryKeyboardView.KeyDef k : row) {
                if (k.type == BlackBerryKeyboardView.KeyType.SPACE) { x = k.rect.centerX(); y = k.rect.centerY(); }
            }
        }
    }

    private void send(int action, float dxDp) {
        long now = SystemClock.uptimeMillis();
        if (action == MotionEvent.ACTION_DOWN) down = now;
        MotionEvent e = MotionEvent.obtain(down, now, action, x + dxDp * dp, y, 0);
        v.dispatchTouchEvent(e);
        e.recycle();
    }

    private static void hold(long ms) {
        ShadowLooper.idleMainLooper(ms, TimeUnit.MILLISECONDS);
    }

    @Test
    public void aTapOfAnyLengthIsASpace() {
        for (int ms : new int[]{40, 120, 179, 181, 250, 400, 700}) {
            did.setLength(0);
            send(MotionEvent.ACTION_DOWN, 0);
            hold(ms / 2);
            send(MotionEvent.ACTION_MOVE, 3);   // a thumb is never quite still
            hold(ms - ms / 2);
            send(MotionEvent.ACTION_UP, 3);
            assertEquals(ms + " ms", "[ ]", did.toString());
            hold(500);
        }
    }

    @Test
    public void aThumbRollingOffIsStillASpace() {
        send(MotionEvent.ACTION_DOWN, 0);
        hold(220);
        for (int d = 2; d <= 8; d += 3) { hold(4); send(MotionEvent.ACTION_MOVE, d); }
        send(MotionEvent.ACTION_UP, 8);
        assertEquals("[ ]", did.toString());
    }

    @Test
    public void aSlideMovesTheCursorAndTypesNothing() {
        send(MotionEvent.ACTION_DOWN, 0);
        hold(200);
        for (int d = 4; d <= 24; d += 4) { hold(60); send(MotionEvent.ACTION_MOVE, d); }
        for (int d = 20; d >= 0; d -= 4) { hold(60); send(MotionEvent.ACTION_MOVE, d); }
        send(MotionEvent.ACTION_UP, 0);   // back where it began: still no space
        assertEquals(">><<", did.toString());
    }

    @Test
    public void aLongStillHoldOpensThePickerOnly() {
        send(MotionEvent.ACTION_DOWN, 0);
        hold(900);
        send(MotionEvent.ACTION_UP, 0);
        assertEquals("picker", did.toString());
    }
}
