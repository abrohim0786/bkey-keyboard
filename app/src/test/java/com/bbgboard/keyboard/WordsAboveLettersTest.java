package com.bbgboard.keyboard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.content.Context;
import android.inputmethodservice.InputMethodService;
import android.os.Looper;
import android.os.SystemClock;
import android.text.InputType;
import android.util.DisplayMetrics;
import android.view.MotionEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.widget.EditText;

import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.Map;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ServiceController;
import org.robolectric.annotation.Config;

/**
 * Regression tests for "Words above the letters" (BlackBerry 10 flick-up prediction):
 * - Auto-cap Shift rebuilds do not wipe floating words off the keys.
 * - Flicking up directly from the floating word label above a key inserts the word.
 * - Fast-typing upward flicks (80ms) and slow controlled upward pulls (35dp) both insert the
 *   predicted word even when Glide Typing is enabled, and drag-lift feedback resets cleanly.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "w411dp-h843dp-port")
public class WordsAboveLettersTest {

    private ServiceController<BlackBerryImeService> controller;
    private BlackBerryImeService ime;
    private BlackBerryKeyboardView keyboardView;
    private EditText field;
    private int reportedSel;
    private float density;

    @Before
    public void setUp() throws Exception {
        Context ctx = RuntimeEnvironment.getApplication();
        KeyboardPreferences prefs = new KeyboardPreferences(ctx);
        prefs.setEnabledLanguages(Arrays.asList(KeyboardPreferences.LANG_EN));
        prefs.setWordsOnKeysEnabled(true);
        prefs.setGlideTypingEnabled(true);
        ctx.getSharedPreferences("bb_keyboard_settings_v7", Context.MODE_PRIVATE).edit()
                .putBoolean("auto_correct_enabled", true)
                .putBoolean("auto_cap_enabled", true)
                .commit();

        controller = Robolectric.buildService(BlackBerryImeService.class).create();
        ime = controller.get();
        View root = ime.onCreateInputView();
        keyboardView = (BlackBerryKeyboardView) getField(ime, "keyboardView");
        density = ctx.getResources().getDisplayMetrics().density;
        layoutView(root);
        openField();
        layoutView(root);
    }

    @After
    public void tearDown() {
        if (controller != null) controller.destroy();
    }

    @Test
    public void firstLetterAutoCapShiftDoesNotWipeKeyWords() throws Exception {
        // Start of a sentence: Shift starts ON.
        assertTrue("Expected initial auto-cap Shift on sentence start", keyboardView.isShift());

        // Type first letter -> auto-cap flips Shift OFF and triggers rebuildKeys().
        ime.onCharacterTyped("T");
        report();
        settle();

        KeyWordOverlay overlay = (KeyWordOverlay) getField(keyboardView, "keyWords");
        assertFalse("Floating words must stay visible after first-letter auto-cap Shift rebuild",
                overlay.isEmpty());

        // Directly calling updateAutoCapitalization(false) after words are placed must also preserve them.
        keyboardView.updateAutoCapitalization(false);
        assertFalse("updateAutoCapitalization(false) must not leave keyWords empty", overlay.isEmpty());
    }

    @Test
    public void flickUpFromFloatingWordLabelInsertsWord() throws Exception {
        type("th");
        KeyWordOverlay overlay = (KeyWordOverlay) getField(keyboardView, "keyWords");
        assertFalse("Expected floating words after typing 'th'", overlay.isEmpty());

        Map.Entry<BlackBerryKeyboardView.KeyDef, String> target = firstPlacedWord(overlay);
        assertNotNull(target);
        BlackBerryKeyboardView.KeyDef k = target.getKey();
        String expectedWord = target.getValue();

        long base = SystemClock.uptimeMillis() + 500L;
        setLastLetterUpTime(base - 300L);
        setLastKeyWordPickTime(SystemClock.uptimeMillis() - 1000L);

        float startX = k.rect.centerX();
        float startY = k.rect.top - 4f * density;
        dispatchSwipe(startX, startY, startX, startY - 35f * density, base, 140L, 4);
        settle();

        assertTrue("Expected '" + expectedWord + "' to be inserted, got: '" + field.getText() + "'",
                field.getText().toString().trim().equalsIgnoreCase(expectedWord));
    }

    @Test
    public void fastTypingFlickUpWorksWithGlideEnabled() throws Exception {
        type("th");
        KeyWordOverlay overlay = (KeyWordOverlay) getField(keyboardView, "keyWords");
        assertFalse(overlay.isEmpty());

        Map.Entry<BlackBerryKeyboardView.KeyDef, String> target = firstPlacedWord(overlay);
        assertNotNull(target);
        BlackBerryKeyboardView.KeyDef k = target.getKey();
        String expectedWord = target.getValue();

        // Only 80ms after the last letter release (well under 190ms SWIPE_SUPPRESSION_MS).
        long base = SystemClock.uptimeMillis() + 500L;
        setLastLetterUpTime(base - 80L);
        setLastKeyWordPickTime(SystemClock.uptimeMillis() - 1000L);

        float startX = k.rect.centerX();
        float startY = k.rect.centerY();
        // Slight horizontal drift (still predominantly upward: -dy > |dx| * 1.15).
        dispatchSwipe(startX, startY, startX + 10f * density, startY - 38f * density, base, 90L, 4);
        settle();

        assertTrue("Fast-typing flick should insert '" + expectedWord + "', got: '" + field.getText() + "'",
                field.getText().toString().trim().equalsIgnoreCase(expectedWord));
    }

    @Test
    public void slowControlledUpwardPullInsertsWordAndResetsDragLift() throws Exception {
        type("th");
        KeyWordOverlay overlay = (KeyWordOverlay) getField(keyboardView, "keyWords");
        assertFalse(overlay.isEmpty());

        Map.Entry<BlackBerryKeyboardView.KeyDef, String> target = firstPlacedWord(overlay);
        assertNotNull(target);
        BlackBerryKeyboardView.KeyDef k = target.getKey();
        String expectedWord = target.getValue();

        long base = SystemClock.uptimeMillis() + 500L;
        setLastLetterUpTime(base - 300L);
        setLastKeyWordPickTime(SystemClock.uptimeMillis() - 1000L);

        float startX = k.rect.centerX();
        float startY = k.rect.centerY();
        // Slow pull: 35dp over 500ms (70 dp/s, below SWIPE_UP_SLOW_SPEED of 200 dp/s).
        MotionEvent down = MotionEvent.obtain(base, base, MotionEvent.ACTION_DOWN, startX, startY, 0);
        keyboardView.dispatchTouchEvent(down);
        down.recycle();

        MotionEvent mid = MotionEvent.obtain(base, base + 250L, MotionEvent.ACTION_MOVE,
                startX, startY - 18f * density, 0);
        keyboardView.dispatchTouchEvent(mid);
        mid.recycle();

        float liftDuringDrag = (Float) getField(keyboardView, "draggingKeyWordLiftPx");
        assertTrue("Expected live upward drag lift during ACTION_MOVE", liftDuringDrag > 0f);

        MotionEvent up = MotionEvent.obtain(base, base + 500L, MotionEvent.ACTION_UP,
                startX, startY - 35f * density, 0);
        keyboardView.dispatchTouchEvent(up);
        up.recycle();
        settle();

        float liftAfterUp = (Float) getField(keyboardView, "draggingKeyWordLiftPx");
        assertEquals("Drag lift must reset on ACTION_UP", 0f, liftAfterUp, 0.01f);
        assertTrue("Slow upward pull should insert '" + expectedWord + "', got: '" + field.getText() + "'",
                field.getText().toString().trim().equalsIgnoreCase(expectedWord));
    }

    private void openField() throws Exception {
        field = new EditText(RuntimeEnvironment.getApplication());
        EditorInfo ei = new EditorInfo();
        ei.inputType = InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                | InputType.TYPE_TEXT_FLAG_AUTO_CORRECT;
        ei.imeOptions = EditorInfo.IME_ACTION_SEND;
        InputConnection ic = field.onCreateInputConnection(ei);
        ei.initialSelStart = 0;
        ei.initialSelEnd = 0;
        for (String name : new String[]{"mStartedInputConnection", "mInputConnection"}) {
            try {
                Field f = InputMethodService.class.getDeclaredField(name);
                f.setAccessible(true);
                f.set(ime, ic);
            } catch (NoSuchFieldException ignored) {
            }
        }
        ime.onStartInput(ei, false);
        ime.onStartInputView(ei, false);
        reportedSel = 0;
        settle();
    }

    private void type(String s) {
        for (int i = 0; i < s.length(); i++) {
            ime.onCharacterTyped(String.valueOf(s.charAt(i)));
            report();
        }
    }

    private void report() {
        int s = field.getSelectionStart(), e = field.getSelectionEnd();
        int cs = android.view.inputmethod.BaseInputConnection.getComposingSpanStart(field.getText());
        int ce = android.view.inputmethod.BaseInputConnection.getComposingSpanEnd(field.getText());
        ime.onUpdateSelection(reportedSel, reportedSel, s, e, cs, ce);
        reportedSel = e;
        settle();
    }

    private void settle() {
        for (int i = 0; i < 40; i++) {
            shadowOf(Looper.getMainLooper()).idle();
            try { Thread.sleep(15); } catch (InterruptedException ignored) { }
        }
        shadowOf(Looper.getMainLooper()).idle();
    }

    private void layoutView(View root) {
        DisplayMetrics dm = root.getResources().getDisplayMetrics();
        root.measure(
                View.MeasureSpec.makeMeasureSpec(dm.widthPixels, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(dm.heightPixels, View.MeasureSpec.AT_MOST));
        root.layout(0, 0, dm.widthPixels, root.getMeasuredHeight());
    }

    private void dispatchSwipe(float x0, float y0, float x1, float y1, long downTime, long durationMs, int steps) {
        MotionEvent down = MotionEvent.obtain(downTime, downTime, MotionEvent.ACTION_DOWN, x0, y0, 0);
        keyboardView.dispatchTouchEvent(down);
        down.recycle();
        for (int i = 1; i <= steps; i++) {
            float t = (float) i / steps;
            long eventTime = downTime + Math.round(durationMs * t);
            float cx = x0 + (x1 - x0) * t;
            float cy = y0 + (y1 - y0) * t;
            MotionEvent move = MotionEvent.obtain(downTime, eventTime, MotionEvent.ACTION_MOVE, cx, cy, 0);
            keyboardView.dispatchTouchEvent(move);
            move.recycle();
        }
        MotionEvent up = MotionEvent.obtain(downTime, downTime + durationMs, MotionEvent.ACTION_UP, x1, y1, 0);
        keyboardView.dispatchTouchEvent(up);
        up.recycle();
    }

    @SuppressWarnings("unchecked")
    private static Map.Entry<BlackBerryKeyboardView.KeyDef, String> firstPlacedWord(KeyWordOverlay overlay) throws Exception {
        Field f = KeyWordOverlay.class.getDeclaredField("wordOnKey");
        f.setAccessible(true);
        Map<BlackBerryKeyboardView.KeyDef, String> map = (Map<BlackBerryKeyboardView.KeyDef, String>) f.get(overlay);
        for (Map.Entry<BlackBerryKeyboardView.KeyDef, String> e : map.entrySet()) {
            if (e.getKey() != null && e.getValue() != null && !e.getValue().isEmpty()) return e;
        }
        return null;
    }

    private void setLastLetterUpTime(long uptime) throws Exception {
        Field f = BlackBerryKeyboardView.class.getDeclaredField("lastLetterUpTime");
        f.setAccessible(true);
        f.setLong(keyboardView, uptime);
    }

    private void setLastKeyWordPickTime(long uptime) throws Exception {
        Field f = BlackBerryKeyboardView.class.getDeclaredField("lastKeyWordPickTime");
        f.setAccessible(true);
        f.setLong(keyboardView, uptime);
    }

    private static Object getField(Object target, String name) throws Exception {
        Field f = target.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f.get(target);
    }
}
