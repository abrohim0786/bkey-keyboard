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

/**
 * The real keyboard service typing into a real Android text field. The app's cursor reports
 * (onUpdateSelection) are sent the way Android sends them: after the text changed, and in the
 * fast-typing tests only after several letters.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class TypingFlowTest {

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
        Settle.now(ime);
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

    @Test
    public void typingLetterByLetter() {
        type("hello world", true);
        assertEquals("hello world", text());
    }

    @Test
    public void fastTypingWithLateCursorReports() {
        type("good", false);   // four letters before the app reports anything
        report();
        type(" morning", false);
        report();
        assertEquals("good morning", text());
    }

    @Test
    public void spaceCorrectsATypo() {
        type("agian", true);
        type(" ", true);
        assertEquals("again ", text());
    }

    @Test
    public void spaceCorrectsATypoWhileTheAppIsBehind() {
        type("agian", false);
        type(" ", false);
        report();
        assertEquals("again ", text());
    }

    @Test
    public void pickTypesTheWordOnShow() throws Exception {
        type("hel", true);
        List<String> shown = barWords();
        String middle = shown.get(1);
        assertFalse("no word on show", middle.isEmpty());
        ime.onSwipeUpSuggestion(1);
        report();
        assertEquals(middle + " ", text());
    }

    /** "Remove the space before . , ?": in French the question mark keeps its space. */
    @Test
    public void frenchKeepsTheSpaceBeforeAQuestionMark() throws Exception {
        for (String lang : new String[]{KeyboardPreferences.LANG_EN, KeyboardPreferences.LANG_FR}) {
            for (String mark : new String[]{"?", ","}) {
                start(lang);
                new KeyboardPreferences(RuntimeEnvironment.getApplication()).setRemoveSpaceBeforePunct(true);
                type("mer", true);
                String word = barWords().get(1);
                ime.onSwipeUpSuggestion(1);
                report();
                type(mark, true);
                boolean kept = lang.equals(KeyboardPreferences.LANG_FR) && mark.equals("?");
                assertEquals(lang, word + (kept ? " " : "") + mark, text());
            }
        }
    }

    private void pickAndType(String letters, String after) throws Exception {
        openField();
        type(letters, true);
        ime.onSwipeUpSuggestion(1);
        report();
        for (char c : after.toCharArray()) {
            if (c == '^') {
                ime.onSwipeUpSuggestion(1);
                report();
            } else type(String.valueOf(c), true);
        }
    }

    @Test
    public void aMarkAfterAPickedWordStaysInItsPlace() throws Exception {
        pickAndType("hel", ".^");
        assertTrue(text(), text().startsWith("hello . "));
        pickAndType("hel", "?");
        assertFalse("words after the mark", barWords().get(1).isEmpty());
        pickAndType("hel", "?^");
        assertTrue(text(), text().startsWith("hello ? "));
        pickAndType("hel", "!he^");
        assertTrue(text(), text().startsWith("hello !") && text().length() > 9);
    }

    @Test
    public void twoSpacesAddAPeriodAfterWordsOnly() throws Exception {
        String[][] cases = {{"hello  ", "hello. "}, {"12  ", "12. "}, {"(hello)  ", "(hello). "}, {"5€  ", "5€. "},
                {"hello?  ", "hello?  "}, {"hello!  ", "hello!  "}, {"hello,  ", "hello,  "}, {"hello.  ", "hello.  "}};
        for (String[] c : cases) {
            openField();
            type(c[0], true);
            assertEquals(c[1], text());
        }
        openField();
        ime.getCurrentInputConnection().commitText("\uD83D\uDE00", 1);
        report();
        type("  ", true);
        assertEquals("\uD83D\uDE00. ", text());
    }

    @Test
    public void spaceAfterAskingMarksAndTheCapitalThatFollows() throws Exception {
        KeyboardPreferences prefs = new KeyboardPreferences(RuntimeEnvironment.getApplication());
        prefs.setAutoSpaceAfterPunctuation(true);
        String[][] cases = {{"hello?w", "hello? w"}, {"hello!!w", "hello!! w"}, {"hello?!w", "hello?! w"},
                {"type !help", "type !help"}, {"x.com/a?b", "x.com/a?b"}, {"!w", "!w"}};
        for (String[] c : cases) {
            openField();
            type(c[0], true);
            assertEquals(c[1], text());
        }
        pickAndType("hel", "!w");
        assertEquals("hello ! w", text());
        Field v = BlackBerryImeService.class.getDeclaredField("keyboardView");
        v.setAccessible(true);
        Field shift = BlackBerryKeyboardView.class.getDeclaredField("isShift");
        shift.setAccessible(true);
        for (boolean on : new boolean[]{true, false}) {
            prefs.setAutoSpaceAfterPunctuation(on);
            openField();
            type("hello?", true);
            assertEquals(on, shift.getBoolean(v.get(ime)));
        }
        prefs.setAutoSpaceAfterPunctuation(true);
        start(KeyboardPreferences.LANG_FR);
        type("merci ?o", true);
        assertEquals("merci ? o", text());
        start(KeyboardPreferences.LANG_HI);
        type("नमस्ते?क", true);
        assertEquals("नमस्ते? क", text());
    }

    /** Typing on after a picked or corrected word must not wait on the app. */
    @Test
    public void typingOnAfterAPickAsksTheAppNothing() throws Exception {
        KeyboardPreferences prefs = new KeyboardPreferences(RuntimeEnvironment.getApplication());
        prefs.setRemoveSpaceBeforePunct(true);
        prefs.setAutoSpaceAfterPunctuation(true);
        openField();
        final InputConnection real = field.onCreateInputConnection(new EditorInfo());
        final int[] asked = {0};
        setConnection((InputConnection) java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{InputConnection.class}, (proxy, method, args) -> {
                    if (method.getName().startsWith("get")) asked[0]++;
                    return method.invoke(real, args);
                }));
        type("hel", true);
        ime.onSwipeUpSuggestion(1);
        report();
        asked[0] = 0;
        type("?you", true);
        assertEquals("hello? you", text());
        assertEquals(0, asked[0]);
        type(" agian ", true);
        asked[0] = 0;
        type("we", true);
        assertEquals("hello? you again we", text());
        assertEquals(0, asked[0]);
    }

    /** What followed the picked word is forgotten once the cursor is moved. */
    @Test
    public void movingAfterAPickLooksAtTheTextAgain() throws Exception {
        openField();
        type("hello you ", true);
        type("hel", true);
        ime.onSwipeUpSuggestion(1);
        report();
        assertEquals("hello you hello ", text());
        field.setSelection(6);   // hello |you
        report();
        type("a", true);
        assertEquals("hello a you hello ", text());
    }

    @Test
    public void pickInAnOtherwiseEmptyFieldKeepsTheWord() throws Exception {
        // The Gemini case: the typed letters are the whole field; the pick must not empty it.
        type("wor", true);
        String middle = barWords().get(1);
        ime.onSwipeUpSuggestion(1);
        report();
        assertEquals(middle + " ", text());
    }

    @Test
    public void pickWithTheCursorInsideTheWord() throws Exception {
        type("helo", true);
        field.setSelection(2);   // he|lo
        report();
        String middle = barWords().get(1);
        assertFalse(middle.isEmpty());
        ime.onSwipeUpSuggestion(1);
        report();
        assertEquals(middle + " ", text());
    }

    @Test
    public void backspaceThenTypeAgain() {
        type("cat", true);
        ime.onBackspaceSingle();
        report();
        type("r", true);
        assertEquals("car", text());
    }

    @Test
    public void newFieldStartsClean() throws Exception {
        type("hello there", true);
        openField();
        type("hi", true);
        assertEquals("hi", text());
        assertTrue(barWords().stream().noneMatch(w -> w.equals("there")));
    }

    private void useLanguage(String code) throws Exception {
        Context ctx = RuntimeEnvironment.getApplication();
        new KeyboardPreferences(ctx).setEnabledLanguages(Arrays.asList(code));
        ime = Robolectric.buildService(BlackBerryImeService.class).create().get();
        ime.onCreateInputView();
        openField();
    }

    @Test
    public void arabicPickInAnEmptyFieldKeepsTheWord() throws Exception {
        // The exact case from the Gemini video: محم alone in the field, then a pick.
        useLanguage(KeyboardPreferences.LANG_AR);
        type("محم", true);
        String middle = barWords().get(1);
        assertFalse("no word on show", middle.isEmpty());
        ime.onSwipeUpSuggestion(1);
        report();
        assertEquals(middle + " ", text());
    }

    @Test
    public void flickTypesTheWordShownOnTheKey() throws Exception {
        Context ctx = RuntimeEnvironment.getApplication();
        ctx.getSharedPreferences("bb_keyboard_settings_v7", Context.MODE_PRIVATE).edit()
                .putBoolean("words_on_keys", true).commit();
        useLanguage(KeyboardPreferences.LANG_EN);
        type("hel", true);
        Field v = BlackBerryImeService.class.getDeclaredField("shownWords");
        v.setAccessible(true);
        @SuppressWarnings("unchecked")
        List<String> shown = (List<String>) v.get(ime);
        assertFalse("no words on show", shown.isEmpty() || shown.get(0).isEmpty());
        ime.onKeyWordFlick(0);
        report();
        assertEquals(shown.get(0) + " ", text());
    }

    // ---- Real touches on the keyboard, as in the swipe-up videos ----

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

    /** Down at (x0, y0), slides to (x1, y1) in moveMs, holds still for holdMs, then lifts. */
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

    @SuppressWarnings("unchecked")
    private java.util.Map<BlackBerryKeyboardView.KeyDef, String> wordsOnKeys(BlackBerryKeyboardView view) throws Exception {
        Field f = BlackBerryKeyboardView.class.getDeclaredField("keyWords");
        f.setAccessible(true);
        Object overlay = f.get(view);
        Field m = KeyWordOverlay.class.getDeclaredField("wordOnKey");
        m.setAccessible(true);
        return new java.util.IdentityHashMap<>((java.util.Map<BlackBerryKeyboardView.KeyDef, String>) m.get(overlay));
    }

    @SuppressWarnings("unchecked")
    private BlackBerryKeyboardView.KeyDef keyFor(BlackBerryKeyboardView view, String letter) throws Exception {
        Field f = BlackBerryKeyboardView.class.getDeclaredField("rows");
        f.setAccessible(true);
        for (List<BlackBerryKeyboardView.KeyDef> row : (List<List<BlackBerryKeyboardView.KeyDef>>) f.get(view))
            for (BlackBerryKeyboardView.KeyDef k : row)
                if (letter.equalsIgnoreCase(k.main)) return k;
        return null;
    }

    private void typeWordFromKeyWithPause(String lang, String typed) throws Exception {
        Context ctx = RuntimeEnvironment.getApplication();
        ctx.getSharedPreferences("bb_keyboard_settings_v7", Context.MODE_PRIVATE).edit()
                .putBoolean("words_on_keys", true).commit();
        useLanguage(lang);
        BlackBerryKeyboardView view = laidOutView();
        type(typed, true);
        java.util.Map<BlackBerryKeyboardView.KeyDef, String> words = wordsOnKeys(view);
        assertFalse("no words above the letters", words.isEmpty());
        float d = view.getResources().getDisplayMetrics().density;
        for (java.util.Map.Entry<BlackBerryKeyboardView.KeyDef, String> e : words.entrySet()) {
            BlackBerryKeyboardView.KeyDef k = e.getKey();
            // As in the videos: start on the key, slide up past its word, stop, then lift.
            float cx = k.rect.centerX(), cy = k.rect.centerY();
            swipe(view, cx, cy, cx, cy - 60 * d, 200, 80);
            report();
            assertEquals(typed + " -> " + e.getValue(), e.getValue() + " ", text());
            openField();
            type(typed, true);
            settle();
            if (wordsOnKeys(view).isEmpty()) return;
        }
    }

    @Test
    public void slideUpToTheWordAndStopStillTypesIt() throws Exception {
        typeWordFromKeyWithPause(KeyboardPreferences.LANG_EN, "hel");
    }

    @Test
    public void arabicSlideUpToTheWordAndStopStillTypesIt() throws Exception {
        typeWordFromKeyWithPause(KeyboardPreferences.LANG_AR, "ال");
    }

    @Test
    public void slowSwipeUpWithAPauseStillPicksFromTheBar() throws Exception {
        useLanguage(KeyboardPreferences.LANG_EN);
        BlackBerryKeyboardView view = laidOutView();
        type("hel", true);
        String middle = barWords().get(1);
        assertFalse("no word on show", middle.isEmpty());
        BlackBerryKeyboardView.KeyDef g = keyFor(view, "g");
        float d = view.getResources().getDisplayMetrics().density;
        swipe(view, g.rect.centerX(), g.rect.centerY(), g.rect.centerX(), g.rect.centerY() - 60 * d, 200, 80);
        report();
        assertEquals(middle + " ", text());
    }

    @Test
    public void shortSlideIsStillALetter() throws Exception {
        useLanguage(KeyboardPreferences.LANG_EN);
        BlackBerryKeyboardView view = laidOutView();
        BlackBerryKeyboardView.KeyDef g = keyFor(view, "g");
        float d = view.getResources().getDisplayMetrics().density;
        swipe(view, g.rect.centerX(), g.rect.centerY(), g.rect.centerX(), g.rect.centerY() - 20 * d, 150, 0);
        report();
        assertEquals("g", text().toLowerCase());
    }

    // ---- Corrections that use where each letter was touched (LatinIME's proximity) ----

    /** Taps each letter of typo on its key's centre, except the letter at slip, which is tapped
     *  on its key's edge next to the key of meant. */
    private void tapWord(BlackBerryKeyboardView view, String typo, int slip, String meant) throws Exception {
        for (int i = 0; i < typo.length(); i++) {
            BlackBerryKeyboardView.KeyDef k = keyFor(view, String.valueOf(typo.charAt(i)));
            float x = k.rect.centerX();
            if (i == slip) {
                BlackBerryKeyboardView.KeyDef m = keyFor(view, meant);
                x = m.rect.centerX() > k.rect.centerX() ? k.rect.right - 3 : k.rect.left + 3;
            }
            swipe(view, x, k.rect.centerY(), x, k.rect.centerY(), 0, 0);
            report();
        }
    }

    @Test
    public void tapOnTheEdgeOfTheNextKeyIsCorrected() throws Exception {
        useLanguage(KeyboardPreferences.LANG_EN);
        BlackBerryKeyboardView view = laidOutView();
        tapWord(view, "ftom", 1, "r");   // "t" touched right by the "r"
        type(" ", true);
        assertEquals("from ", text().toLowerCase());
    }

    @Test
    public void aClearWordIsCorrectedByLikelihoodWhenTheTouchesAreKnown() throws Exception {
        useLanguage(KeyboardPreferences.LANG_EN);
        BlackBerryKeyboardView view = laidOutView();
        tapWord(view, "lettr", -1, null);   // a letter left out, every key hit in its centre
        type(" ", true);
        assertEquals("letter ", text().toLowerCase());
    }

    @Test
    public void aLetterFarFromTheTouchIsNotChangedOnItsOwn() throws Exception {
        useLanguage(KeyboardPreferences.LANG_EN);
        BlackBerryKeyboardView view = laidOutView();
        tapWord(view, "ehat", -1, null);    // "that" is far more common, but t is far from e
        type(" ", true);
        assertEquals("ehat ", text().toLowerCase());
    }

    @Test
    public void germanSlipShownByTheTouchIsCorrected() throws Exception {
        useLanguage(KeyboardPreferences.LANG_DE);
        BlackBerryKeyboardView view = laidOutView();
        tapWord(view, "bittr", 4, "e");     // "r" touched right by the "e"
        type(" ", true);
        assertEquals("bitte ", text().toLowerCase());
    }

    @Test
    public void germanWordTouchedInTheKeyCentreIsLeftAlone() throws Exception {
        useLanguage(KeyboardPreferences.LANG_DE);
        BlackBerryKeyboardView view = laidOutView();
        tapWord(view, "bittr", -1, null);
        type(" ", true);
        assertEquals("bittr ", text().toLowerCase());
    }

    @Test
    public void twoWordsWithoutTheSpaceAreOfferedNotPutIn() throws Exception {
        Field pe = BlackBerryImeService.class.getDeclaredField("predictionEngine");
        pe.setAccessible(true);
        PredictionEngine engine = (PredictionEngine) pe.get(ime);
        assertTrue(engine.getThreeSuggestions("thisis", "", false).contains("this is"));
        type("thisis ", true);
        assertEquals("thisis ", text());
    }

    @Test
    public void sameSlipWithoutTouchesIsLeftAlone() throws Exception {
        // Typed without touch points (as from a hardware keyboard): too unsure to change.
        type("bsll ", true);   // ball, bell or bull
        assertEquals("bsll ", text());
    }

    @Test
    public void arabicTapOnTheEdgeOfTheNextKeyIsCorrected() throws Exception {
        useLanguage(KeyboardPreferences.LANG_AR);
        BlackBerryKeyboardView view = laidOutView();
        tapWord(view, "\u0647\u0646\u0644\u0643", 2, "\u0627");   // هنلك, "ل" touched by "ا"
        type(" ", true);
        assertEquals("\u0647\u0646\u0627\u0643 ", text());       // هناك
    }

    @Test
    public void touchesOfAnEarlierWordAreNotUsed() throws Exception {
        TapProximity.Keys keys = laidOutView().keyGeometry();
        TapProximity.Trace t = new TapProximity.Trace();
        t.add("a", new float[]{1, 1});
        t.add(" ", null);
        assertTrue("the space's own correction still sees the word", t.snapshot("a", keys) != null);
        t.removeLast();   // the space deleted: back at the end of "a"
        t.add("b", new float[]{2, 2});
        assertTrue(t.snapshot("ab", keys) != null);
        t.add(" ", null);
        t.add("c", new float[]{3, 3});
        assertTrue(t.snapshot("c", keys) != null);
        assertTrue("an earlier word is gone", t.snapshot("abc", keys) == null);
    }

    @Test
    public void swipeDownWithAPauseOpensTheSymbols() throws Exception {
        Context ctx = RuntimeEnvironment.getApplication();
        ctx.getSharedPreferences("bb_keyboard_settings_v7", Context.MODE_PRIVATE).edit()
                .putBoolean("swipe_down_symbols_enabled", true).commit();
        useLanguage(KeyboardPreferences.LANG_EN);
        BlackBerryKeyboardView view = laidOutView();
        Field sym = BlackBerryKeyboardView.class.getDeclaredField("isSymbols");
        sym.setAccessible(true);
        BlackBerryKeyboardView.KeyDef t = keyFor(view, "t");
        float d = view.getResources().getDisplayMetrics().density;
        // Too short (20dp): a letter, and the letters stay.
        swipe(view, t.rect.centerX(), t.rect.centerY(), t.rect.centerX(), t.rect.centerY() + 20 * d, 150, 0);
        assertFalse((Boolean) sym.get(view));
        // 50dp, then a short stop before lifting: the symbols.
        swipe(view, t.rect.centerX(), t.rect.centerY(), t.rect.centerX(), t.rect.centerY() + 50 * d, 150, 50);
        assertTrue((Boolean) sym.get(view));
    }

    @Test
    public void arabicWordWithAPrefixIsNotCorrected() throws Exception {
        // والتفاعل was changed to التفاعل before the extra word lists.
        useLanguage(KeyboardPreferences.LANG_AR);
        type("\u0648\u0627\u0644\u062a\u0641\u0627\u0639\u0644 ", true);
        assertEquals("\u0648\u0627\u0644\u062a\u0641\u0627\u0639\u0644 ", text());
    }

    @Test
    public void extraEnglishWordIsNotCorrected() throws Exception {
        type("spokeswoman ", true);
        assertEquals("spokeswoman ", text());
    }

    @Test
    public void spaceAboveTheKeyboardDoesNotTakeTouches() throws Exception {
        Field f = BlackBerryImeService.class.getDeclaredField("imeFrame");
        f.setAccessible(true);
        android.widget.FrameLayout frame = (android.widget.FrameLayout) f.get(ime);
        Field r = BlackBerryImeService.class.getDeclaredField("rootContainer");
        r.setAccessible(true);
        android.view.View root = (android.view.View) r.get(ime);
        // Measured as Android measures the keyboard window: at most the whole screen.
        frame.measure(android.view.View.MeasureSpec.makeMeasureSpec(1080, android.view.View.MeasureSpec.EXACTLY),
                android.view.View.MeasureSpec.makeMeasureSpec(2400, android.view.View.MeasureSpec.AT_MOST));
        frame.layout(0, 0, frame.getMeasuredWidth(), frame.getMeasuredHeight());
        float d = frame.getResources().getDisplayMetrics().density;
        // Only the keyboard plus the flying words' space, never the whole screen.
        assertTrue("window " + frame.getHeight() + " of 2400", frame.getHeight() < 2400);
        assertEquals(Math.round(110 * d), root.getTop());
        assertEquals(frame.getHeight(), root.getBottom());
        BlackBerryKeyboardView kv = laidOutView();
        android.view.View layer = kv.flyingWordLayer();
        assertTrue(layer.getParent() == frame);
        assertEquals(frame.getHeight(), layer.getHeight());
        // The window itself is see-through: only the keyboard paints a colour.
        android.view.Window w = ime.getWindow().getWindow();
        android.graphics.drawable.Drawable bg = w.getDecorView().getBackground();
        assertTrue("window background " + bg, bg == null || bg.getOpacity() != android.graphics.PixelFormat.OPAQUE);
    }

    @SuppressWarnings("unchecked")
    private Integer learnedCount(String w) throws Exception {
        Field pe = BlackBerryImeService.class.getDeclaredField("predictionEngine");
        pe.setAccessible(true);
        Object eng = pe.get(ime);
        Field lw = PredictionEngine.class.getDeclaredField("learnedWords");
        lw.setAccessible(true);
        synchronized (eng) {
            return ((java.util.Map<String, Integer>) lw.get(eng)).get(w);
        }
    }

    @Test
    public void aWordDeletedRightAfterItIsTypedIsUnlearned() throws Exception {
        type("xqzjvk ", true);
        type("xqzjvk ", true);
        for (int i = 0; i < 50 && learnedCount("xqzjvk") == null; i++) { Thread.sleep(20); settle(); }
        Field pe = BlackBerryImeService.class.getDeclaredField("predictionEngine");
        pe.setAccessible(true);
        Field lw = PredictionEngine.class.getDeclaredField("learnedWords");
        lw.setAccessible(true);
        assertEquals("learned " + lw.get(pe.get(ime)) + " text=" + text(), Integer.valueOf(2), learnedCount("xqzjvk"));
        ime.onBackspaceSingle();   // the space
        report();
        ime.onBackspaceSingle();   // into the word: it was not wanted
        report();
        settle();
        assertEquals(Integer.valueOf(1), learnedCount("xqzjvk"));
    }

    @Test
    public void aWordSwipedAwayRightAfterItIsTypedIsUnlearned() throws Exception {
        type("xqzjvk ", true);
        type("xqzjvk ", true);
        for (int i = 0; i < 50 && learnedCount("xqzjvk") == null; i++) { Thread.sleep(20); settle(); }
        assertEquals(Integer.valueOf(2), learnedCount("xqzjvk"));
        ime.onSwipeLeftDeleteWord();
        report();
        assertEquals("xqzjvk ", text());
        assertEquals(Integer.valueOf(1), learnedCount("xqzjvk"));
        // The word before it was kept when it was typed: swiping it away later changes nothing.
        ime.onSwipeLeftDeleteWord();
        report();
        assertEquals("", text());
        assertEquals(Integer.valueOf(1), learnedCount("xqzjvk"));
    }

    @Test
    @SuppressWarnings("unchecked")
    public void aWordTypedOnceIsForgottenAfterTwoWeeks() throws Exception {
        PredictionEngine engine = new PredictionEngine(RuntimeEnvironment.getApplication(),
                new KeyboardPreferences(RuntimeEnvironment.getApplication()));
        for (int i = 0; i < 200 && !engine.learnWordAndTransition("xqzold", "", "", false, true, true); i++) Thread.sleep(20);
        engine.learnWordAndTransition("xqznew", "", false);
        for (int i = 0; i < 3; i++) engine.learnWordAndTransition("xqzkept", "", false);
        Field days = PredictionEngine.class.getDeclaredField("learnedWordDay");
        days.setAccessible(true);
        java.util.Map<String, Integer> day = (java.util.Map<String, Integer>) days.get(engine);
        int today = day.get("xqznew");
        day.put("xqzold", today - 15);
        day.put("xqznew", today - 14);
        day.put("xqzkept", today - 31);
        java.lang.reflect.Method forget = PredictionEngine.class.getDeclaredMethod("forgetOldOneOffWords");
        forget.setAccessible(true);
        forget.invoke(engine);
        Field words = PredictionEngine.class.getDeclaredField("learnedWords");
        words.setAccessible(true);
        java.util.Set<String> left = ((java.util.Map<String, Integer>) words.get(engine)).keySet();
        assertTrue(left.toString(), !left.contains("xqzold") && left.contains("xqznew") && left.contains("xqzkept"));
    }

    @Test
    public void theWordBeforeDecidesBetweenNearCorrections() throws Exception {
        Field pe = BlackBerryImeService.class.getDeclaredField("predictionEngine");
        pe.setAccessible(true);
        PredictionEngine engine = (PredictionEngine) pe.get(ime);
        for (int i = 0; i < 4; i++) {
            engine.learnWordAndTransition("qzvorn", "red", false);
            engine.learnWordAndTransition("qzvorm", "blue", false);
        }
        assertEquals("qzvorn", engine.findAutoCorrection("qzvorb", false, false, null, "red"));
        assertEquals("qzvorm", engine.findAutoCorrection("qzvorb", false, false, null, "blue"));
    }

    /** Holds on space, then slides right by dist in moveMs: returns how far the cursor went left-to-right. */
    @SuppressWarnings("unchecked")
    private int cursorSlide(float distDp, long moveMs) throws Exception {
        BlackBerryKeyboardView view = laidOutView();
        type("aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa", true);
        field.setSelection(0);
        report();
        Field f = BlackBerryKeyboardView.class.getDeclaredField("rows");
        f.setAccessible(true);
        BlackBerryKeyboardView.KeyDef space = null;
        for (List<BlackBerryKeyboardView.KeyDef> row : (List<List<BlackBerryKeyboardView.KeyDef>>) f.get(view))
            for (BlackBerryKeyboardView.KeyDef k : row)
                if (k.type == BlackBerryKeyboardView.KeyType.SPACE) space = k;
        assertNotNull(space);
        float d = view.getResources().getDisplayMetrics().density;
        float x0 = space.rect.left + 10 * d, y = space.rect.centerY();
        long down = android.os.SystemClock.uptimeMillis();
        view.onTouchEvent(android.view.MotionEvent.obtain(down, down, android.view.MotionEvent.ACTION_DOWN, x0, y, 0));
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(250));
        long t0 = android.os.SystemClock.uptimeMillis();
        for (int i = 1; i <= 10; i++) {
            view.onTouchEvent(android.view.MotionEvent.obtain(down, t0 + moveMs * i / 10, android.view.MotionEvent.ACTION_MOVE,
                    x0 + distDp * d * i / 10, y, 0));
        }
        settle();
        return field.getSelectionStart();
    }

    @Test
    public void aSlowCursorSlideMovesOneLetterPerStep() throws Exception {
        assertEquals(6, cursorSlide(60, 600));        // 100dp/s
    }

    @Test
    public void aFastCursorSlideMovesFurther() throws Exception {
        int moved = cursorSlide(60, 20);              // 3000dp/s: about x3
        assertTrue("moved " + moved, moved >= 14);
    }

    @Test
    public void banglaBackspaceDeletesTheLastTypedCharacterFirst() throws Exception {
        new KeyboardPreferences(RuntimeEnvironment.getApplication()).setBanglaLayout(2);
        useLanguage(KeyboardPreferences.LANG_BN);
        type("\u0986\u09AE\u09BF \u0995\u09CD\u09B0\u09BF", true);   // আমি ক্রি
        String[] after = {"\u0986\u09AE\u09BF \u0995\u09CD\u09B0", "\u0986\u09AE\u09BF \u0995\u09CD",
                "\u0986\u09AE\u09BF \u0995", "\u0986\u09AE\u09BF ", "\u0986\u09AE\u09BF", "\u0986\u09AE"};
        for (String expected : after) {
            ime.onBackspaceSingle();
            report();
            assertEquals(expected, text());
        }
    }

    /** Words full of joined letters: each comes out exactly, and backspace undoes one key at a time. */
    @Test
    public void banglaJoinedLettersTypeAndDeleteOneByOneOnProbhat() throws Exception {
        String[] words = {
                "\u09AC\u09BF\u09B6\u09CD\u09AC\u09AC\u09BF\u09A6\u09CD\u09AF\u09BE\u09B2\u09DF",   // university
                "\u09B0\u0995\u09CD\u09B7\u09A3\u09BE\u09AC\u09C7\u0995\u09CD\u09B7\u09A3",   // maintenance
                "\u0985\u09AD\u09BF\u099C\u09CD\u099E",   // experienced
                "\u09B6\u09CD\u09B0\u09C0\u09AE\u09A4\u09BF"   // a title, Mrs
        };
        java.util.Set<String> keys = new java.util.HashSet<>();
        for (boolean shift : new boolean[]{false, true}) {
            for (List<BlackBerryKeyboardView.KeyDef> row : ProbhatLayout.rows(shift)) {
                for (BlackBerryKeyboardView.KeyDef k : row) {
                    keys.add(k.main);
                    keys.addAll(k.alts);
                }
            }
        }
        new KeyboardPreferences(RuntimeEnvironment.getApplication()).setBanglaLayout(2);
        useLanguage(KeyboardPreferences.LANG_BN);
        String before = "\u0986\u09AE\u09BF ";   // a word before, which must stay
        type(before, true);
        for (String word : words) {
            for (int i = 0; i < word.length(); i++) {
                assertTrue(word + " " + i, keys.contains(word.substring(i, i + 1)));
                type(word.substring(i, i + 1), true);
                assertEquals(before + word.substring(0, i + 1), text());
            }
            for (int i = word.length() - 1; i >= 0; i--) {
                ime.onBackspaceSingle();
                report();
                assertEquals(before + word.substring(0, i), text());
            }
        }
    }

    @Test
    public void swahiliFixesACommonMisspellingAndKeepsRealWords() throws Exception {
        useLanguage(KeyboardPreferences.LANG_SW);
        type("ambyo ", true);
        assertEquals("ambayo ", text());
        type("habari ", true);
        assertEquals("ambayo habari ", text());
    }

    @Test
    public void hungarianFixesMisspellingsMissingMarksAndSlips() throws Exception {
        useLanguage(KeyboardPreferences.LANG_HU);
        type("koszonom muszály ", true);
        assertEquals("köszönöm muszáj ", text());
        type("ajkor ", true);   // the key next to K
        assertEquals("köszönöm muszáj akkor ", text());
        // Real words and names stay as typed.
        type("mar meg kor Zsolt ", true);
        assertEquals("köszönöm muszáj akkor mar meg kor Zsolt ", text());
    }

    @Test
    public void greekAddsTheTonosToAnEverydayWordAndKeepsRealWords() throws Exception {
        useLanguage(KeyboardPreferences.LANG_EL);
        type("ευχαριστω ", true);
        assertEquals("ευχαριστώ ", text());
        type("και ", true);
        assertEquals("ευχαριστώ και ", text());
        // Two accented forms (αλλά / άλλα): left as typed.
        type("αλλα ", true);
        assertEquals("ευχαριστώ και αλλα ", text());
    }

    @Test
    public void vietnameseTelexWritesTheMarksInPlace() throws Exception {
        useLanguage(KeyboardPreferences.LANG_VI);
        type("Tooi yeeu tieengs Vieejt", true);
        assertEquals("Tôi yêu tiếng Việt", text());
        // Backspace takes one letter off, and typing goes on from there.
        ime.onBackspaceSingle();
        report();
        assertEquals("Tôi yêu tiếng Việ", text());
        type("t nguwowif", true);
        assertEquals("Tôi yêu tiếng Việt người", text());
        // A link or an address keeps its letters.
        type(" www.aas me@as", true);
        assertEquals("Tôi yêu tiếng Việt người www.aas me@as", text());
    }

    @Test
    public void vietnameseSuggestsBeforeTheMarksAreTyped() throws Exception {
        useLanguage(KeyboardPreferences.LANG_VI);
        type("khong", true);
        settle();
        assertTrue(barWords().toString(), barWords().contains("không"));
        type(" tie", true);
        type("e", true);
        settle();
        assertTrue(barWords().toString(), barWords().contains("tiền") || barWords().contains("tiếng"));
    }

    @Test
    public void vietnameseOffersTheRestOfAWordOfTwoSyllables() throws Exception {
        useLanguage(KeyboardPreferences.LANG_VI);
        type("camr ", true);
        settle();
        assertTrue(barWords().toString(), barWords().contains("ơn"));
        type("o", true);
        settle();
        assertTrue(barWords().toString(), barWords().contains("ơn"));
    }

    @Test
    public void vietnamesePutsWordsWithTheSameLettersFirst() throws Exception {
        useLanguage(KeyboardPreferences.LANG_VI);
        type("chi", true);
        settle();
        assertTrue(barWords().toString(), barWords().contains("chị"));
        // A word that only lacks its marks is not treated as a slip.
        type(" bien", true);
        settle();
        assertTrue(barWords().toString(), barWords().contains("biển"));
        type(" khoong ", true);
        settle();
        assertTrue(barWords().toString(), barWords().contains("phải"));
    }

    @Test
    public void otherLanguagesNeverUseTelex() throws Exception {
        useLanguage(KeyboardPreferences.LANG_EN);
        type("as aa dd ow", true);
        assertEquals("as aa dd ow", text());
    }

    private void putCursorIn(String before, String after) {
        field.setText(before + after);
        field.setSelection(before.length());
        report();
    }

    private String textWithCursor() {
        int at = field.getSelectionStart();
        return text().substring(0, at) + "|" + text().substring(at);
    }

    /** Picks two words in a row before " {after}": neither joins or deletes the word after them. */
    private void pickTwoWordsMidText(String before, String after, String first, String second) throws Exception {
        putCursorIn(before, " " + after);
        type(first, true);
        String one = barWords().get(1);
        ime.onSwipeUpSuggestion(1);
        report();
        assertEquals(before + one + " |" + after, textWithCursor());
        type(second, true);
        assertEquals(before + one + " " + second + "| " + after, textWithCursor());
        String two = barWords().get(1);
        ime.onSwipeUpSuggestion(1);
        report();
        assertEquals(before + one + " " + two + " |" + after, textWithCursor());
    }

    @Test
    public void picksMidTextKeepTheNextWord() throws Exception {
        pickTwoWordsMidText("I want ", "today", "wat", "no");
    }

    @Test
    public void picksMidTextKeepTheNextWordInBanglaProbhat() throws Exception {
        ime.onDestroy();
        new KeyboardPreferences(RuntimeEnvironment.getApplication()).setBanglaLayout(2);
        start(KeyboardPreferences.LANG_BN);
        pickTwoWordsMidText("আমি ", "খাই", "ভা", "এ");
    }

    /** Brackets and quotes around a word stay when it is picked from the bar, in every language. */
    @Test
    public void bracketsAroundAPickedWordStay() throws Exception {
        String[][] langs = {{"bn", "ভা"}, {"en", "wat"}, {"ar", "كيف"}, {"fr", "bonj"}, {"hi", "नम"}, {"fa", "سلا"}, {"ru", "прив"}};
        String[][] marks = {{"(", ")"}, {"[", "]"}, {"{", "}"}, {"<", ">"}, {"\"", "\""}, {"“", "”"}, {"«", "»"}, {"(\"", "\")"}};
        for (String[] l : langs) {
            ime.onDestroy();
            new KeyboardPreferences(RuntimeEnvironment.getApplication()).setBanglaLayout(2);
            start(l[0]);
            for (String[] m : marks) {
                pickAfter(l[1] + " " + m[0], l[1], "");
                pickAfter(l[1] + " " + m[0], l[1], m[1]);
                openField();   // the bracket alone: the next word goes right after it
                type(l[1] + " " + m[0], true);
                ime.onSwipeUpSuggestion(1);
                report();
                assertTrue(text(), text().startsWith(l[1] + " " + m[0]) && text().charAt(l[1].length() + 1 + m[0].length()) != ' ');
            }
            pickAfter(l[1] + "(", l[1], "");
        }
    }

    @Test
    public void quotesAroundACorrectedWordStay() throws Exception {
        for (String[] q : new String[][]{{"(teh", "(the "}, {"\"teh\"", "\"the\" "}, {"'teh'", "'teh' "}, {"<3", "<3 "}, {":(", ":( "}}) {
            openField();
            type(q[0] + " ", true);
            assertEquals(q[1], text().toLowerCase());
        }
    }

    private void pickAfter(String before, String typed, String after) throws Exception {
        openField();
        type(before + typed + after, true);
        String word = barWords().get(1);
        assertTrue(word, !word.isEmpty() && Character.isLetter(word.charAt(0)));
        ime.onSwipeUpSuggestion(1);
        report();
        assertEquals(before + (word.endsWith(after) ? word : word + after) + " ", text());
    }

    @Test
    public void typingAfterAMidTextPickAddsOneSpaceOnly() throws Exception {
        putCursorIn("I want ", " today");
        type("wat", true);
        String word = barWords().get(1);
        ime.onSwipeUpSuggestion(1);
        report();
        type(" ", true);     // the habit of pressing space after a pick
        type("now", true);
        assertEquals("I want " + word + " now| today", textWithCursor());
    }

    @Test
    public void typingAfterAPickAtTheEndIsUnchanged() throws Exception {
        type("hel", true);
        String word = barWords().get(1);
        ime.onSwipeUpSuggestion(1);
        report();
        type("now", true);
        assertEquals(word + " now|", textWithCursor());
    }

    @Test
    public void correctionMidTextKeepsTheNextWord() throws Exception {
        putCursorIn("I want ", " today");
        type("agian ", true);
        assertEquals("I want again |today", textWithCursor());   // one space, not two
        type("no", true);
        assertEquals("I want again no| today", textWithCursor());
        String word = barWords().get(1);
        ime.onSwipeUpSuggestion(1);
        report();
        assertEquals("I want again " + word + " |today", textWithCursor());
    }

    @Test
    public void correctionMidTextIsStillUndoneByBackspace() throws Exception {
        putCursorIn("I want ", " today");
        type("agian ", true);
        ime.onBackspaceSingle();
        report();
        assertTrue(textWithCursor(), text().startsWith("I want agian") && text().endsWith("today"));
    }

    @Test
    public void hinglishIsTypedAsWritten() throws Exception {
        ime.onDestroy();
        start(KeyboardPreferences.LANG_HI_LATN);
        type("nhi yaar kyu krna thik hai ", true);
        assertEquals("nhi yaar kyu krna thik hai ", text());
        openField();
        type("muuhe ", true);
        assertEquals("mujhe ", text());
        type("zaroo", true);
        assertTrue(barWords().toString(), barWords().contains("zaroorat"));
    }

    /** Both languages in one sentence, auto-correct on, from either keyboard: nothing is changed. */
    @Test
    public void hinglishAndEnglishMixedInOneSentence() throws Exception {
        String hin = KeyboardPreferences.LANG_HI_LATN, en = KeyboardPreferences.LANG_EN;
        new KeyboardPreferences(RuntimeEnvironment.getApplication()).setMultilingualPair(en, hin);
        for (String[] langs : new String[][]{{hin, en}, {en, hin}}) {
            ime.onDestroy();
            start(langs);
            for (String s : new String[]{"yaar meeting kitne baje hai ", "mujhe office jana hai please wait ",
                    "the movie was bahut acchi ", "main theek hoon thanks "}) {
                openField();
                for (String w : s.split("(?<= )")) {
                    type(w, false);
                    report();
                }
                assertEquals(langs[0], s, text());
            }
            openField();
            type("bahut ", true);
            assertTrue(langs[0] + barWords(), barWords().contains("accha"));
            type("good ", true);
            assertTrue(langs[0] + barWords(), barWords().contains("morning"));
        }
    }

    @Test
    public void hinglishPunctuationUndoAndPicks() throws Exception {
        String hin = KeyboardPreferences.LANG_HI_LATN, en = KeyboardPreferences.LANG_EN;
        new KeyboardPreferences(RuntimeEnvironment.getApplication()).setMultilingualPair(en, hin);
        ime.onDestroy();
        start(hin, en);
        for (String w : new String[]{"arre", ", ", "kya", "? ", "nhi", "! ", "dhire ", "dhire ", "ok", ". "}) {
            type(w, false);
            report();
        }
        assertEquals("arre, kya? nhi! dhire dhire ok. ", text());
        openField();
        type("muuhe", false);
        report();
        type(" ", true);
        assertEquals("mujhe ", text());
        ime.onBackspaceSingle();   // undoes the correction
        report();
        assertTrue(text(), text().startsWith("muuhe"));
        pickTwoWordsMidText("aaj ", "karo", "mee", "nah");
    }

    @Test
    public void wordAfterADotGetsItsOwnSuggestions() throws Exception {
        type("look.keyboa", true);
        assertTrue(barWords().toString(), barWords().contains("keyboard"));
        ime.onSwipeUpSuggestion(barWords().indexOf("keyboard"));
        report();
        assertEquals("look.keyboard ", text());
    }

    @Test
    public void wordAfterADotIsReplacedMidText() throws Exception {
        type("emojis look different now", true);
        field.setSelection("emojis look".length());
        report();
        type(".keyboa", true);
        ime.onSwipeUpSuggestion(barWords().indexOf("keyboard"));
        report();
        assertEquals("emojis look.keyboard different now", text());
    }

    @Test
    public void addressesAndFileNamesStayAsTyped() throws Exception {
        for (String t : new String[]{"main.py", "app.js", "readme.md", "google.com", "google.con", "look.dont", "hello.agian", "e.g", "me@mail.com"}) {
            openField();
            type(t + " ", true);
            assertEquals(t + " ", text());
            openField();
            type(t, true);
            ime.onEnterKey();
            report();
            assertEquals(t, text());
        }
    }

    @Test
    public void catalanDotBetweenTwoLsStillOffersItsWord() throws Exception {
        start(KeyboardPreferences.LANG_CA);
        type("col.legi", true);
        assertTrue(barWords().toString(), barWords().contains("col\u00B7legi"));
    }
}
