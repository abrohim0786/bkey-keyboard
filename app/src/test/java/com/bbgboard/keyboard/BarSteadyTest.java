package com.bbgboard.keyboard;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.content.Context;
import android.inputmethodservice.InputMethodService;
import android.os.Looper;
import android.os.SystemClock;
import android.text.InputType;
import android.view.MotionEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.widget.EditText;

import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/** Deleting fast, by taps or a held Backspace: the bar never goes empty and comes back. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "w384dp-h832dp-port-xhdpi")
public class BarSteadyTest {

    private BlackBerryImeService ime;
    private BlackBerryKeyboardView keys;
    private EditText field;
    private int reported;
    private long down;

    private static Object get(Class<?> c, Object from, String name) throws Exception {
        Field f = c.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(from);
    }

    private static void set(Object ime, String name, Object value) throws Exception {
        try {
            Field f = InputMethodService.class.getDeclaredField(name);
            f.setAccessible(true);
            f.set(ime, value);
        } catch (NoSuchFieldException ignored) {
            // not in this framework version
        }
    }

    private void open(String lang, int type, String text) throws Exception {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        Context ctx = RuntimeEnvironment.getApplication();
        new KeyboardPreferences(ctx).setEnabledLanguages(Arrays.asList(lang));
        ime = Robolectric.buildService(BlackBerryImeService.class).create().get();
        View frame = ime.onCreateInputView();
        activity.setContentView(frame);
        field = new EditText(ctx);
        field.setInputType(type);
        field.setText(text);
        field.setSelection(text.length());
        EditorInfo ei = new EditorInfo();
        InputConnection ic = field.onCreateInputConnection(ei);
        ei.inputType = type;
        ei.initialSelStart = ei.initialSelEnd = text.length();
        set(ime, "mStartedInputConnection", ic);
        set(ime, "mInputConnection", ic);
        set(ime, "mInputEditorInfo", ei);
        ime.onStartInput(ei, false);
        ime.onStartInputView(ei, false);
        reported = text.length();
        keys = (BlackBerryKeyboardView) get(BlackBerryImeService.class, ime, "keyboardView");
        frame.measure(View.MeasureSpec.makeMeasureSpec(768, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(1600, View.MeasureSpec.AT_MOST));
        frame.layout(0, 0, 768, frame.getMeasuredHeight());
        Settle.now(ime);
        shadowOf(Looper.getMainLooper()).idleFor(800, TimeUnit.MILLISECONDS);
        Settle.now(ime);
    }

    @SuppressWarnings("unchecked")
    private boolean barIsEmpty() throws Exception {
        if (keys.toolsOnShow()) return false;
        List<String> held = (List<String>) get(BlackBerryKeyboardView.class, keys, "heldWords");
        List<String> words = held != null ? held : (List<String>) get(BlackBerryKeyboardView.class, keys, "suggestions");
        if (held == null && keys.isToolbarIdleMode()) return true;
        for (String w : words) if (!w.isEmpty()) return false;
        return true;
    }

    private void pass(int ms, String what) throws Exception {
        for (int t = 0; t < ms; t += 8) {
            shadowOf(Looper.getMainLooper()).idleFor(8, TimeUnit.MILLISECONDS);
            int at = field.getSelectionStart();
            if (at != reported) {
                ime.onUpdateSelection(reported, reported, at, at, -1, -1);
                reported = at;
            }
            Settle.now(ime);
            if (field.length() > 0) assertFalse(what + " with " + field.length() + " left", barIsEmpty());
        }
    }

    @SuppressWarnings("unchecked")
    private void backspace(int action) throws Exception {
        for (List<BlackBerryKeyboardView.KeyDef> row : (List<List<BlackBerryKeyboardView.KeyDef>>) get(BlackBerryKeyboardView.class, keys, "rows")) {
            for (BlackBerryKeyboardView.KeyDef k : row) {
                if (k.type != BlackBerryKeyboardView.KeyType.BACKSPACE) continue;
                long now = SystemClock.uptimeMillis();
                if (action == MotionEvent.ACTION_DOWN) down = now;
                MotionEvent e = MotionEvent.obtain(down, now, action, k.rect.centerX(), k.rect.centerY(), 0);
                keys.dispatchTouchEvent(e);
                e.recycle();
                return;
            }
        }
    }

    @Test
    public void theBarStaysFilledWhileDeleting() throws Exception {
        Object[][] fields = {
                {KeyboardPreferences.LANG_EN, InputType.TYPE_CLASS_NUMBER, "123456"},
                {KeyboardPreferences.LANG_EN, InputType.TYPE_CLASS_TEXT, "hello 12, good"},
                {KeyboardPreferences.LANG_AR, InputType.TYPE_CLASS_TEXT, "\u0643\u064A\u0641 12 \u0637\u064A\u0628"}};
        for (Object[] f : fields) for (boolean hold : new boolean[]{true, false}) {
            String text = (String) f[2], what = text + (hold ? " held" : " taps");
            open((String) f[0], (Integer) f[1], text);
            if (hold) {
                backspace(MotionEvent.ACTION_DOWN);
                for (int i = 0; i < 300 && field.length() > 0; i++) pass(16, what);
                backspace(MotionEvent.ACTION_UP);
            } else {
                for (int i = 0; i < text.length(); i++) {
                    backspace(MotionEvent.ACTION_DOWN);
                    pass(40, what);
                    backspace(MotionEvent.ACTION_UP);
                    pass(48, what);
                }
            }
            assertTrue(what, field.length() == 0);
            pass(800, what);
            assertFalse(what + ", at the end", barIsEmpty());
        }
    }
}
