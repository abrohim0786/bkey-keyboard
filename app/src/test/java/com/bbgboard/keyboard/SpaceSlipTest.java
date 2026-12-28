package com.bbgboard.keyboard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.content.Context;
import android.inputmethodservice.InputMethodService;
import android.os.Looper;
import android.text.InputType;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.widget.EditText;

import org.robolectric.RuntimeEnvironment;

import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.List;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/** A letter hit instead of the space ("thankbyou") offers the two words, only when the touch was by the space key. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class SpaceSlipTest {

    private BlackBerryImeService ime;
    private EditText field;
    private int reportedSel;

    @Before
    public void setUp() throws Exception {
        start(KeyboardPreferences.LANG_EN);
    }

    private void start(String... langs) throws Exception {
        Context ctx = RuntimeEnvironment.getApplication();
        KeyboardPreferences prefs = new KeyboardPreferences(ctx);
        prefs.setEnabledLanguages(Arrays.asList(langs));
        // Auto-correct is off by default; these tests check it too.
        ctx.getSharedPreferences("bb_keyboard_settings_v7", Context.MODE_PRIVATE).edit()
                .putBoolean("auto_correct_enabled", true).commit();
        ime = Robolectric.buildService(BlackBerryImeService.class).create().get();
        ime.onCreateInputView();
        openField();
    }

    private void openField() throws Exception {
        field = new EditText(RuntimeEnvironment.getApplication());
        EditorInfo ei = new EditorInfo();
        ei.inputType = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_AUTO_CORRECT;
        ei.imeOptions = EditorInfo.IME_ACTION_SEND;
        InputConnection ic = field.onCreateInputConnection(ei);
        ei.initialSelStart = 0;
        ei.initialSelEnd = 0;
        setConnection(ic);
        ime.onStartInput(ei, false);
        ime.onStartInputView(ei, false);
        reportedSel = 0;
        settle();
    }

    private void setConnection(InputConnection ic) throws Exception {
        for (String name : new String[]{"mStartedInputConnection", "mInputConnection"}) {
            try {
                Field f = InputMethodService.class.getDeclaredField(name);
                f.setAccessible(true);
                f.set(ime, ic);
            } catch (NoSuchFieldException ignored) {
                // not in this framework version
            }
        }
    }

    /** What Android does after the text changed: tell the keyboard where the cursor is now. */
    private void report() {
        int s = field.getSelectionStart(), e = field.getSelectionEnd();
        int cs = android.view.inputmethod.BaseInputConnection.getComposingSpanStart(field.getText());
        int ce = android.view.inputmethod.BaseInputConnection.getComposingSpanEnd(field.getText());
        ime.onUpdateSelection(reportedSel, reportedSel, s, e, cs, ce);
        reportedSel = e;
        settle();
    }

    /** Lets the background word lists finish and the main thread show their results. */
    private void settle() {
        for (int i = 0; i < 40; i++) {
            shadowOf(Looper.getMainLooper()).idle();
            try { Thread.sleep(15); } catch (InterruptedException ignored) { }
        }
        shadowOf(Looper.getMainLooper()).idle();
    }

    private void type(String s, boolean reportEach) {
        for (int i = 0; i < s.length(); i++) {
            ime.onCharacterTyped(String.valueOf(s.charAt(i)));
            if (reportEach) report();
        }
    }

    private String text() {
        return field.getText().toString();
    }

    @SuppressWarnings("unchecked")
    private List<String> barWords() throws Exception {
        Field f = BlackBerryKeyboardView.class.getDeclaredField("suggestions");
        f.setAccessible(true);
        Field v = BlackBerryImeService.class.getDeclaredField("keyboardView");
        v.setAccessible(true);
        return (List<String>) f.get(v.get(ime));
    }

    private void useLanguage(String code) throws Exception {
        Context ctx = RuntimeEnvironment.getApplication();
        new KeyboardPreferences(ctx).setEnabledLanguages(Arrays.asList(code));
        ime = Robolectric.buildService(BlackBerryImeService.class).create().get();
        ime.onCreateInputView();
        openField();
    }

    private BlackBerryKeyboardView laidOutView() throws Exception {
        Field v = BlackBerryImeService.class.getDeclaredField("keyboardView");
        v.setAccessible(true);
        BlackBerryKeyboardView view = (BlackBerryKeyboardView) v.get(ime);
        view.measure(android.view.View.MeasureSpec.makeMeasureSpec(1080, android.view.View.MeasureSpec.EXACTLY),
                android.view.View.MeasureSpec.makeMeasureSpec(0, android.view.View.MeasureSpec.UNSPECIFIED));
        view.layout(0, 0, view.getMeasuredWidth(), view.getMeasuredHeight());
        settle();
        return view;
    }

    private BlackBerryKeyboardView.KeyDef keyFor(BlackBerryKeyboardView view, String letter) throws Exception {
        Field f = BlackBerryKeyboardView.class.getDeclaredField("rows");
        f.setAccessible(true);
        for (List<BlackBerryKeyboardView.KeyDef> row : (List<List<BlackBerryKeyboardView.KeyDef>>) f.get(view))
            for (BlackBerryKeyboardView.KeyDef k : row)
                if (letter.equalsIgnoreCase(k.main)) return k;
        return null;
    }

    private void swipe(BlackBerryKeyboardView view, float x0, float y0, float x1, float y1,
                       long moveMs, long holdMs) {
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(1));
        long down = android.os.SystemClock.uptimeMillis();
        view.onTouchEvent(android.view.MotionEvent.obtain(down, down, android.view.MotionEvent.ACTION_DOWN, x0, y0, 0));
        int steps = 10;
        for (int i = 1; i <= steps; i++) {
            long t = down + moveMs * i / steps;
            float f = i / (float) steps;
            view.onTouchEvent(android.view.MotionEvent.obtain(down, t, android.view.MotionEvent.ACTION_MOVE,
                    x0 + (x1 - x0) * f, y0 + (y1 - y0) * f, 0));
        }
        long end = down + moveMs;
        for (long t = end + 16; t <= end + holdMs; t += 16) {
            view.onTouchEvent(android.view.MotionEvent.obtain(down, t, android.view.MotionEvent.ACTION_MOVE, x1, y1, 0));
        }
        long up = end + holdMs;
        view.onTouchEvent(android.view.MotionEvent.obtain(down, up, android.view.MotionEvent.ACTION_UP, x1, y1, 0));
        settle();
    }

    /** Taps the word on its keys; the letter at slip is touched at the bottom edge, by the space key. */
    private List<String> tap(BlackBerryKeyboardView view, String typed, int slip) throws Exception {
        for (int i = 0; i < typed.length(); i++) {
            BlackBerryKeyboardView.KeyDef k = keyFor(view, String.valueOf(typed.charAt(i)));
            float y = i == slip ? k.rect.bottom - 2 : k.rect.centerY();
            swipe(view, k.rect.centerX(), y, k.rect.centerX(), y, 0, 0);
            report();
        }
        settle();
        return barWords();
    }

    private void clear() throws Exception {
        field.setText("");
        openField();
    }

    @Test
    public void aLetterTouchedByTheSpaceOffersTwoWords() throws Exception {
        useLanguage(KeyboardPreferences.LANG_EN);
        BlackBerryKeyboardView view = laidOutView();
        List<String> bar = tap(view, "thankbyou", 5);
        assertTrue(bar.toString(), bar.stream().anyMatch("thank you"::equalsIgnoreCase));
        type(" ", true);
        assertEquals("never changed on its own", "thankbyou ", text().toLowerCase());
    }

    @Test
    public void aLetterTouchedInItsMiddleDoesNot() throws Exception {
        useLanguage(KeyboardPreferences.LANG_EN);
        BlackBerryKeyboardView view = laidOutView();
        List<String> bar = tap(view, "thankbyou", -1);
        assertFalse(bar.toString(), bar.stream().anyMatch("thank you"::equalsIgnoreCase));
    }

    @Test
    public void realWordsAndArabic() throws Exception {
        useLanguage(KeyboardPreferences.LANG_EN);
        BlackBerryKeyboardView view = laidOutView();
        for (String w : new String[]{"number", "invite"}) {
            int slip = w.replaceAll("[^bvnm]", "#").replace("#", " ").indexOf(w.replaceAll("[^bvnm]", "").charAt(0));
            List<String> bar = tap(view, w, slip);
            assertFalse(w + bar, bar.stream().anyMatch(s -> s != null && s.indexOf(' ') >= 0));
            clear();
        }
        useLanguage(KeyboardPreferences.LANG_AR);
        view = laidOutView();
        String typed = "\u0634\u0643\u0631\u0627\u0649\u0644\u0643";   // شكرا + ى + لك
        List<String> bar = tap(view, typed, 4);
        assertTrue(bar.toString(), bar.contains("\u0634\u0643\u0631\u0627 \u0644\u0643"));
    }

    @Test
    public void commonEnglishWordsAreOneWordNotTwo() throws Exception {
        useLanguage(KeyboardPreferences.LANG_EN);
        BlackBerryKeyboardView view = laidOutView();
        List<String> bar = tap(view, "thhem", -1);
        assertTrue(bar.toString(), bar.stream().anyMatch("them"::equalsIgnoreCase));
        clear();
        bar = tap(view, "helo", -1);
        assertTrue(bar.toString(), bar.stream().anyMatch("hello"::equalsIgnoreCase));
    }
}
