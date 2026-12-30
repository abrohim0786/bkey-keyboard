package com.bbgboard.keyboard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.graphics.RectF;
import android.os.Looper;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;

/** The listening screen: as tall as the keyboard, its mic and keys do their work, and the letters come back. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "w390dp-h844dp-xxhdpi")
public class ListenScreenTest {

    private final List<String> calls = new ArrayList<>();
    private BlackBerryKeyboardView view;

    private Object get(String name) throws Exception {
        Field f = BlackBerryKeyboardView.class.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(view);
    }

    private int measure(int w) {
        view.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.AT_MOST));
        view.layout(0, 0, w, view.getMeasuredHeight());
        return view.getMeasuredHeight();
    }

    private void open(KeyboardPreferences prefs, String lang) throws Exception {
        Context c = RuntimeEnvironment.getApplication();
        prefs.setEnabledLanguages(Arrays.asList(lang));
        view = new BlackBerryKeyboardView(c, prefs, new SoundController(c, prefs));
        Object listener = Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{BlackBerryKeyboardView.KeyboardActionListener.class}, (proxy, m, args) -> {
                    calls.add(m.getName() + (args != null && args[0] instanceof String ? " " + args[0] : ""));
                    return m.getReturnType() == boolean.class ? (Object) true : null;
                });
        view.setKeyboardActionListener((BlackBerryKeyboardView.KeyboardActionListener) listener);
        view.switchToLanguage(lang);
        calls.clear();
    }

    private float[] mic() throws Exception {
        Method m = BlackBerryKeyboardView.class.getDeclaredMethod("listenMicPlace");
        m.setAccessible(true);
        return (float[]) m.invoke(view);
    }

    private void touch(int action, float x, float y) {
        long now = SystemClock.uptimeMillis();
        MotionEvent e = MotionEvent.obtain(now, now, action, x, y, 0);
        view.dispatchTouchEvent(e);
        e.recycle();
    }

    @SuppressWarnings("unchecked")
    private RectF key(BlackBerryKeyboardView.KeyType type) throws Exception {
        List<List<BlackBerryKeyboardView.KeyDef>> rows = (List<List<BlackBerryKeyboardView.KeyDef>>) get("rows");
        for (BlackBerryKeyboardView.KeyDef k : rows.get(rows.size() - 1)) if (k.type == type) return k.rect;
        throw new AssertionError(type);
    }

    private List<String> tap(BlackBerryKeyboardView.KeyType type) throws Exception {
        RectF r = key(type);
        calls.clear();
        touch(MotionEvent.ACTION_DOWN, r.centerX(), r.centerY());
        touch(MotionEvent.ACTION_UP, r.centerX(), r.centerY());
        return new ArrayList<>(calls);
    }

    /** Every language, size, one-handed, split, the number row and sideways: the same height, everything in its place. */
    @Test
    public void itFitsEverywhere() throws Exception {
        for (String lang : KeyboardPreferences.ALL_LANGUAGES) for (float size : new float[]{0.64f, KeyboardPreferences.DEFAULT_KEYBOARD_SCALE, 1.45f})
        for (int split : new int[]{1, 2}) for (boolean numbers : new boolean[]{false, true}) for (int w : new int[]{800, 1170, 2532}) {
            String id = lang + " " + size + " split " + split + " numbers " + numbers + " " + w;
            RuntimeEnvironment.setQualifiers(w == 2532 ? "+land" : "+port");
            KeyboardPreferences prefs = new KeyboardPreferences(RuntimeEnvironment.getApplication());
            prefs.setKeyboardScale("", size);
            prefs.setSplitKeyboardMode(split);
            prefs.setNumberRowEnabled(numbers);
            open(prefs, lang);
            int h = measure(w);
            view.openListenScreen("on", "off");
            assertEquals(id, h, measure(w));
            float[] p = mic();
            float bar = view.getSuggestionBarHeightPx(), bottom = key(BlackBerryKeyboardView.KeyType.SPACE).top;
            assertTrue(id + " mic " + p[2], p[2] > 12f * 3);
            assertTrue(id, p[1] - p[2] * 1.7f >= bar && p[1] + p[2] * 1.7f < p[3] && p[3] < bottom);
            view.closeListenScreen();
            assertEquals(id, h, measure(w));
        }
    }

    @Test
    public void whatEachKeyDoes() throws Exception {
        open(new KeyboardPreferences(RuntimeEnvironment.getApplication()), KeyboardPreferences.LANG_AR);
        measure(1170);
        view.openListenScreen("on", "off");
        measure(1170);
        float[] p = mic();
        touch(MotionEvent.ACTION_DOWN, p[0], p[1]);
        touch(MotionEvent.ACTION_UP, p[0], p[1]);
        assertEquals(Arrays.asList("onListenMic"), calls);
        assertEquals(Arrays.asList("onListenKey", "onCharacterTyped ؟"), tap(BlackBerryKeyboardView.KeyType.PERIOD));
        assertEquals(Arrays.asList("onListenKey", "onCharacterTyped  "), tap(BlackBerryKeyboardView.KeyType.SPACE));
        assertEquals(Arrays.asList("onListenKey", "onBackspaceSingle"), tap(BlackBerryKeyboardView.KeyType.BACKSPACE));
        assertEquals(Arrays.asList("onListenKey", "onEnterKey"), tap(BlackBerryKeyboardView.KeyType.ENTER));
        assertEquals(Arrays.asList("onListenClose"), tap(BlackBerryKeyboardView.KeyType.KEYBOARD));
        // Beside the mic nothing happens, and the letters under it are not typed.
        calls.clear();
        touch(MotionEvent.ACTION_DOWN, 40, p[1]);
        touch(MotionEvent.ACTION_UP, 40, p[1]);
        touch(MotionEvent.ACTION_DOWN, 585, 40);
        touch(MotionEvent.ACTION_UP, 585, 40);
        assertTrue(calls.toString(), calls.isEmpty());
    }

    @Test
    public void holdingBackspaceKeepsDeletingUntilItIsLetGo() throws Exception {
        open(new KeyboardPreferences(RuntimeEnvironment.getApplication()), KeyboardPreferences.LANG_EN);
        measure(1170);
        view.openListenScreen("on", "off");
        measure(1170);
        RectF r = key(BlackBerryKeyboardView.KeyType.BACKSPACE);
        touch(MotionEvent.ACTION_DOWN, r.centerX(), r.centerY());
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(900));
        assertTrue(calls.toString(), calls.stream().filter("onBackspaceRepeat"::equals).count() > 3);
        touch(MotionEvent.ACTION_UP, r.centerX(), r.centerY());
        calls.clear();
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(900));
        assertTrue(calls.isEmpty());
        view.closeListenScreen();
        assertFalse(view.isListenScreenOpen());
    }
}
