package com.bbgboard.keyboard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.content.Context;
import android.inputmethodservice.InputMethodService;
import android.os.Looper;
import android.text.InputType;
import android.text.Selection;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.view.inputmethod.InputConnectionWrapper;
import android.widget.EditText;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Random;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/** Deleting: the field always ends as expected, and the app is not asked for its text at each delete. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class DeleteFlowTest {

    private String opened;
    private BlackBerryImeService ime;
    private EditText field;
    private int reported;
    private int asked;

    private void open(String lang, String text) throws Exception {
        Context ctx = RuntimeEnvironment.getApplication();
        new KeyboardPreferences(ctx).setEnabledLanguages(Arrays.asList(lang));
        KeyboardPreferences p = new KeyboardPreferences(ctx);
        String wanted = lang + p.getBanglaLayout() + p.getHindiLayout();
        if (!wanted.equals(opened)) {   // each keyboard holds its word lists: one for all the texts of a language
            ime = Robolectric.buildService(BlackBerryImeService.class).create().get();
            ime.onCreateInputView();
            opened = wanted;
        } else {
            ime.onFinishInputView(true);
            ime.onFinishInput();
        }
        field = new EditText(ctx);
        field.setText(text);
        field.setSelection(text.length());
        EditorInfo ei = new EditorInfo();
        ei.inputType = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE;
        InputConnection real = field.onCreateInputConnection(ei);
        ei.inputType = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE;
        ei.initialSelStart = ei.initialSelEnd = text.length();
        InputConnection ic = new InputConnectionWrapper(real, true) {
            @Override public CharSequence getTextBeforeCursor(int n, int flags) { asked++; return super.getTextBeforeCursor(n, flags); }
            @Override public CharSequence getSelectedText(int flags) { asked++; return super.getSelectedText(flags); }
        };
        for (String name : new String[]{"mStartedInputConnection", "mInputConnection"}) {
            try {
                Field f = InputMethodService.class.getDeclaredField(name);
                f.setAccessible(true);
                f.set(ime, ic);
            } catch (NoSuchFieldException ignored) { }
        }
        ime.onStartInput(ei, false);
        ime.onStartInputView(ei, false);
        reported = text.length();
        idle();
    }

    private void idle() { shadowOf(Looper.getMainLooper()).idle(); }

    private void report() {
        int s = field.getSelectionStart(), e = field.getSelectionEnd();
        ime.onUpdateSelection(reported, reported, s, e,
                android.view.inputmethod.BaseInputConnection.getComposingSpanStart(field.getText()),
                android.view.inputmethod.BaseInputConnection.getComposingSpanEnd(field.getText()));
        reported = e;
        idle();
    }

    private String text() { return field.getText().toString(); }

    @Test
    public void typingAndDeletingAsksTheAppLittle() throws Exception {
        open(KeyboardPreferences.LANG_EN, "some words before this ");
        for (char c : "hello".toCharArray()) { ime.onCharacterTyped("" + c); report(); }
        asked = 0;
        for (int i = 0; i < 5; i++) { ime.onBackspaceSingle(); report(); }
        for (char c : "there".toCharArray()) { ime.onCharacterTyped("" + c); report(); }
        System.out.println("ASKED " + asked);
        assertEquals("some words before this there", text());
        assertTrue("asked " + asked, asked <= 1);
    }

    @Test
    public void aSpaceAsksTheAppNothing() throws Exception {
        Method start = BlackBerryImeService.class.getDeclaredMethod("learnedWordAtSentenceStart", String.class);
        start.setAccessible(true);
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < 30; i++) s.append("some words ");
        for (String lang : new String[]{KeyboardPreferences.LANG_EN, KeyboardPreferences.LANG_FR}) {
            open(lang, s + "end. ");
            ime.onCharacterTyped("t"); report();
            asked = 0;
            for (char c : "his is good and long ".toCharArray()) {
                ime.onCharacterTyped("" + c); report();
                if (text().endsWith("end. this ")) assertEquals(true, start.invoke(ime, "this"));
                if (text().endsWith(" good ")) assertEquals(false, start.invoke(ime, "good"));
            }
            assertEquals(s + "end. this is good and long ", text());
            assertEquals(lang, 0, asked);
        }
    }

    @Test
    public void aHeldDeleteEmptiesALongField() throws Exception {
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < 60; i++) s.append("word").append(i).append(' ');
        open(KeyboardPreferences.LANG_EN, s.toString());
        int n = s.length();
        for (int i = 0; i < n; i++) assertTrue("stopped with " + field.length() + " left", deleteHeld(i));
        assertEquals("", text());
    }

    private boolean deleteHeld(int i) {
        boolean more = ime.onBackspaceRepeat();
        if (i % 3 != 0) report();     // some reports come late
        return more;
    }

    @Test
    public void aSelectionIsDeletedWhole() throws Exception {
        open(KeyboardPreferences.LANG_EN, "one two ");
        for (char c : "abc".toCharArray()) { ime.onCharacterTyped("" + c); report(); }
        ime.onBackspaceSingle(); report();
        Selection.setSelection(field.getText(), 0, 4);
        report();
        ime.onBackspaceSingle(); report();
        assertEquals("two ab", text());
    }

    @Test
    public void emojiGoWhole() throws Exception {
        open(KeyboardPreferences.LANG_EN, "a\uD83D\uDE00\u2764\uFE0Fb");
        ime.onBackspaceSingle(); report();
        ime.onBackspaceSingle(); report();
        assertEquals("a\uD83D\uDE00", text());
        ime.onBackspaceSingle(); report();
        assertEquals("a", text());
    }

    /** Typing, deleting, swiping, selecting and moving in any order, with and without reports from
     *  the app: what the keyboard knows is always the field's real text. */
    @Test
    public void whatIsKnownIsAlwaysTheRealText() throws Exception {
        Method known = BlackBerryImeService.class.getDeclaredMethod("textBefore90", InputConnection.class);
        known.setAccessible(true);
        String[] langs = {KeyboardPreferences.LANG_EN, KeyboardPreferences.LANG_AR};
        String[] letters = {"abcdet .,", "ابتثلم ،."};
        for (int l = 0; l < 2; l++) for (int seed = 0; seed < 12; seed++) {
            Random r = new Random(seed);
            open(langs[l], seed % 2 == 0 ? "" : "start of a text ");
            StringBuilder log = new StringBuilder();
            for (int step = 0; step < 150; step++) {
                int what = r.nextInt(20);
                if (what < 10) ime.onCharacterTyped("" + letters[l].charAt(r.nextInt(letters[l].length())));
                else if (what < 15) ime.onBackspaceSingle();
                else if (what < 17) ime.onBackspaceRepeat();
                else if (what == 17) ime.onSwipeLeftDeleteWord();
                else {
                    int a = r.nextInt(field.length() + 1), b = what == 18 ? a : r.nextInt(field.length() + 1);
                    report();
                    field.setSelection(Math.min(a, b), Math.max(a, b));
                    report();
                }
                log.append(what).append(' ');
                if (r.nextInt(3) > 0) report(); else idle();
                String real = text().substring(0, field.getSelectionStart());
                String k = (String) known.invoke(ime, ime.getCurrentInputConnection());
                assertTrue(langs[l] + " seed " + seed + " steps " + log + " knows [" + k + "] real [" + real + "]",
                        real.endsWith(k) && (k.length() >= Math.min(real.length(), TypingTextCache.MIN_AFTER_DELETE)));
            }
        }
    }

    /** Scripts whose letters join or are built from several signs, and words typed in English
     *  letters: the text is the same as when the app is asked again before and after every step. */
    @Test
    public void everyScriptDeletesAsWhenTheAppIsAsked() throws Exception {
        String bn = "\u0995\u09CD\u09B7\u09BF\u09CB\u0982\u0981\u09B0\u09AF\u09C7 ";
        String hi = "\u0915\u094D\u0937\u093F\u094B\u0902\u0930\u093C\u0947 ";
        Object[][] cases = {
                {KeyboardPreferences.LANG_BN, 0, "amikrsthoi .,"}, {KeyboardPreferences.LANG_BN, 0, bn},
                {KeyboardPreferences.LANG_BN, 1, bn}, {KeyboardPreferences.LANG_BN, 2, bn},
                {KeyboardPreferences.LANG_HI, 0, "namstekrio .,"}, {KeyboardPreferences.LANG_HI, 1, hi},
                {KeyboardPreferences.LANG_HI_LATN, 0, "namstekrio ."}, {KeyboardPreferences.LANG_VI, 0, "aaeoowdsfrxjtn ."},
                {KeyboardPreferences.LANG_AR, 0, "\u0627\u0628\u0644\u0645\u064B\u0651 \u060C"},
                {KeyboardPreferences.LANG_FA, 0, "\u0645\u06CC\u200C\u06A9\u0646 "}, {KeyboardPreferences.LANG_UR, 0, "\u06A9\u06CC\u06D2\u06BE "},
                {KeyboardPreferences.LANG_EL, 0, "\u03B1\u03AC\u03C3\u03C2 "}, {KeyboardPreferences.LANG_FR, 0, "e\u00E9\u0301t' "}};
        for (Object[] c : cases) for (int seed = 0; seed < 5; seed++) {
            String kept = run((String) c[0], (Integer) c[1], (String) c[2], seed, false);
            String asked = run((String) c[0], (Integer) c[1], (String) c[2], seed, true);
            System.out.println("TXT " + c[0] + c[1] + " " + seed + " " + kept.replace('\n', '~'));
            assertEquals(c[0] + " layout " + c[1] + " seed " + seed, asked, kept);
        }
    }

    /** The field's text after every step. */
    private String run(String lang, int layout, String letters, int seed, boolean askAlways) throws Exception {
        KeyboardPreferences prefs = new KeyboardPreferences(RuntimeEnvironment.getApplication());
        prefs.setBanglaLayout(layout);
        prefs.setHindiLayout(layout);
        open(lang, "");
        Random r = new Random(seed);
        StringBuilder all = new StringBuilder();
        for (int step = 0; step < 70; step++) {
            if (askAlways) forget();
            int what = r.nextInt(20);
            if (what < 12) ime.onCharacterTyped("" + letters.charAt(r.nextInt(letters.length())));
            else if (what < 16) ime.onBackspaceSingle();
            else if (what < 18) ime.onBackspaceRepeat();
            else if (what == 18) ime.onSwipeLeftDeleteWord();
            else { field.setSelection(r.nextInt(field.length() + 1)); }
            if (askAlways) forget();
            report();
            all.append(text()).append('\n');
        }
        return all.toString();
    }

    private void forget() throws Exception {
        Method m = BlackBerryImeService.class.getDeclaredMethod("invalidateTextCache");
        m.setAccessible(true);
        m.invoke(ime);
    }
}
