package com.bbgboard.keyboard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.content.Context;
import android.graphics.RectF;
import android.os.Looper;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/** The long-press pop-up: inside the keyboard, its first option above the key, and each option typed by sliding onto it. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "w390dp-h844dp-xxhdpi")
public class LongPressPopupTest {
    private final List<String> typed = new ArrayList<>();
    private BlackBerryKeyboardView view;
    private long downAt;

    private Object get(String name) throws Exception {
        Field f = BlackBerryKeyboardView.class.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(view);
    }

    private void open(String lang) throws Exception {
        Context ctx = RuntimeEnvironment.getApplication();
        KeyboardPreferences prefs = new KeyboardPreferences(ctx);
        prefs.setEnabledLanguages(Arrays.asList(lang));
        view = new BlackBerryKeyboardView(ctx, prefs, new SoundController(ctx, prefs));
        Object listener = Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{BlackBerryKeyboardView.KeyboardActionListener.class}, (proxy, m, args) -> {
                    if (m.getName().equals("onCharacterTyped")) typed.add((String) args[0]);
                    return m.getReturnType() == boolean.class ? (Object) false : m.getReturnType() == int.class ? (Object) 0 : null;
                });
        for (Field f : BlackBerryKeyboardView.class.getDeclaredFields()) {
            if (f.getType() != BlackBerryKeyboardView.KeyboardActionListener.class) continue;
            f.setAccessible(true);
            f.set(view, listener);
        }
        view.switchToLanguage(lang);
        view.measure(View.MeasureSpec.makeMeasureSpec(1170, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.AT_MOST));
        view.layout(0, 0, 1170, view.getMeasuredHeight());
    }

    private void touch(int action, float x, float y) {
        long now = SystemClock.uptimeMillis();
        if (action == MotionEvent.ACTION_DOWN) downAt = now;
        view.dispatchTouchEvent(MotionEvent.obtain(downAt, now, action, x, y, 0));
    }

    @SuppressWarnings("unchecked")
    private BlackBerryKeyboardView.KeyDef key(String main) throws Exception {
        for (List<BlackBerryKeyboardView.KeyDef> row : (List<List<BlackBerryKeyboardView.KeyDef>>) get("rows")) {
            for (BlackBerryKeyboardView.KeyDef k : row) if (main.equalsIgnoreCase(k.main)) return k;
        }
        throw new AssertionError(main);
    }

    @SuppressWarnings("unchecked")
    private void check(String lang, String main) throws Exception {
        open(lang);
        int count = key(main).alts.size();
        for (int i = 0; i < count; i++) {
            RectF k = key(main).rect;
            float x = k.centerX(), y = k.centerY();
            touch(MotionEvent.ACTION_DOWN, x, y);
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(900));
            String id = lang + " " + main + " option " + i;
            assertTrue(id, (Boolean) get("isLongPressPopupVisible"));
            RectF box = (RectF) get("longPressPopupBoxRect");
            assertTrue(id, box.left >= 0 && box.right <= 1170 && box.top >= 0 && box.bottom < k.centerY());
            List<RectF> cells = (List<RectF>) get("longPressCellRects");
            assertTrue(id, cells.get(0).left <= x && cells.get(0).right >= x);
            String option = ((List<String>) get("longPressOptions")).get(i);
            if (i > 0) touch(MotionEvent.ACTION_MOVE, cells.get(i).centerX(), y);
            typed.clear();
            touch(MotionEvent.ACTION_UP, i > 0 ? cells.get(i).centerX() : x, y);
            assertEquals(id, Arrays.asList(option), typed);
            assertFalse(id, (Boolean) get("isLongPressPopupVisible"));
        }
    }

    @Test
    public void everyOptionIsTypedFromAnyPlaceOnTheKeyboard() throws Exception {
        check("ar", "ا");
        check("en", "e");
        check("fr", "a");
        check("fr", "e");
        check("de", "o");   // nine options near the right edge
        check("de", "u");
        check("vi", "a");   // eight options at the left edge
        check("es", ".");   // eight options, almost the whole width
    }

    @Test
    public void frenchELongPressStartsWithItsAccent() throws Exception {
        open("fr");
        assertEquals(Arrays.asList("é", "3", "è", "ê", "ë", "E"), key("e").alts);
        assertEquals("1", key("a").alts.get(0));   // the other letters keep their digit first
        open("pt");
        assertEquals("3", key("e").alts.get(0));
    }
}
