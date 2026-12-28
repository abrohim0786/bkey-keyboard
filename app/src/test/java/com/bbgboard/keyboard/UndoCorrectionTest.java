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

/** Undoing an auto-correction with Backspace: the word put in no longer counts as one the user typed. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class UndoCorrectionTest {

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


    @SuppressWarnings("unchecked")
    private int typed(String word) throws Exception {
        Field engine = BlackBerryImeService.class.getDeclaredField("predictionEngine");
        engine.setAccessible(true);
        Field words = PredictionEngine.class.getDeclaredField("learnedWords");
        words.setAccessible(true);
        return ((java.util.Map<String, Integer>) words.get(engine.get(ime))).getOrDefault(word, 0);
    }

    private void backspace() throws Exception {
        ime.onBackspaceSingle();
        report();
        settle();
    }

    @Test
    public void aRejectedCorrectionIsNotCountedAsTyped() throws Exception {
        useLanguage(KeyboardPreferences.LANG_EN);
        type("becuase ", true);
        settle();
        assertEquals("because ", text());
        assertEquals("kept: counted", 1, typed("because"));

        type("becuase ", true);
        settle();
        assertEquals("because because ", text());
        assertEquals(2, typed("because"));
        backspace();
        assertEquals("because becuase", text());
        assertEquals("rejected: only the first one counts", 1, typed("because"));

        type(" ", true);
        settle();
        assertEquals("because becuase ", text());
        assertEquals("the word kept instead counts", 1, typed("becuase"));
        assertEquals(1, typed("because"));
    }
}
