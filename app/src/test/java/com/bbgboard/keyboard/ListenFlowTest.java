package com.bbgboard.keyboard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.inputmethodservice.InputMethodService;
import android.os.Bundle;
import android.speech.RecognitionListener;
import android.speech.SpeechRecognizer;
import android.text.InputType;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.widget.EditText;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;

/** Voice typing through the listening screen: pause, go on, typing by hand in between, and leaving it. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, shadows = {ListenFlowTest.Recognizer.class})
public class ListenFlowTest {

    @Implements(SpeechRecognizer.class)
    public static class Recognizer {
        static RecognitionListener listener;
        static int started, cancelled;

        @Implementation protected static boolean isRecognitionAvailable(Context c) { return true; }
        @Implementation protected static SpeechRecognizer createSpeechRecognizer(Context c) {
            return org.robolectric.shadow.api.Shadow.newInstanceOf(SpeechRecognizer.class);
        }
        @Implementation protected void setRecognitionListener(RecognitionListener l) { listener = l; }
        @Implementation protected void startListening(Intent i) { started++; }
        @Implementation protected void stopListening() {}
        @Implementation protected void cancel() { cancelled++; }
        @Implementation protected void destroy() {}
    }

    private BlackBerryImeService ime;
    private BlackBerryKeyboardView view;
    private EditText field;

    @Before
    public void setUp() throws Exception {
        Recognizer.started = Recognizer.cancelled = 0;
        Shadows.shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(Manifest.permission.RECORD_AUDIO);
        KeyboardPreferences prefs = new KeyboardPreferences(RuntimeEnvironment.getApplication());
        prefs.setEnabledLanguages(Arrays.asList(KeyboardPreferences.LANG_EN));
        prefs.setAdvancedVoiceTypingEnabled(false);
        ime = Robolectric.buildService(BlackBerryImeService.class).create().get();
        Shadows.shadowOf(ime).grantPermissions(Manifest.permission.RECORD_AUDIO);
        ime.onCreateInputView();
        Field f = BlackBerryImeService.class.getDeclaredField("keyboardView");
        f.setAccessible(true);
        view = (BlackBerryKeyboardView) f.get(ime);
        field = new EditText(RuntimeEnvironment.getApplication());
        openField(false);
        ime.onVoiceInputRequested();
        assertTrue(view.isListenScreenOpen());
        assertTrue(listening());
    }

    private void openField(boolean restarting) throws Exception {
        EditorInfo ei = new EditorInfo();
        ei.inputType = InputType.TYPE_CLASS_TEXT;
        InputConnection ic = field.onCreateInputConnection(ei);
        for (String name : new String[]{"mStartedInputConnection", "mInputConnection"}) {
            try {
                Field f = InputMethodService.class.getDeclaredField(name);
                f.setAccessible(true);
                f.set(ime, ic);
            } catch (NoSuchFieldException ignored) {
                // not in this framework version
            }
        }
        ime.onStartInput(ei, restarting);
        ime.onStartInputView(ei, restarting);
        Settle.now(ime);
    }

    /** What the screen shows. */
    private boolean listening() throws Exception {
        Field f = BlackBerryKeyboardView.class.getDeclaredField("voiceListening");
        f.setAccessible(true);
        return (Boolean) f.get(view);
    }

    private static Bundle words(String s) {
        Bundle b = new Bundle();
        b.putStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION, new ArrayList<>(Arrays.asList(s)));
        return b;
    }

    private String text() {
        return field.getText().toString();
    }

    @Test
    public void pauseKeepsTheScreenAndTheLastWords() throws Exception {
        Recognizer.listener.onPartialResults(words("hello wor"));
        ime.onListenMic();
        assertFalse(listening());
        Recognizer.listener.onResults(words("hello world"));
        Settle.now(ime);
        assertEquals("hello world ", text());
        assertTrue(view.isListenScreenOpen());
        ime.onListenMic();
        assertTrue(listening());
        assertEquals(2, Recognizer.started);
        Recognizer.listener.onSegmentResults(words("again"));
        assertEquals("hello world again ", text());
    }

    @Test
    public void aQuickSecondTapGoesOnOnceTheLastWordsCame() throws Exception {
        ime.onListenMic();
        ime.onListenMic();
        assertTrue(listening());
        assertEquals(1, Recognizer.started);
        Recognizer.listener.onResults(words("one"));
        Settle.now(ime);
        assertEquals(2, Recognizer.started);
        assertTrue(listening());
        assertEquals("one ", text());
    }

    @Test
    public void whenTheServiceStopsByItselfTheScreenStays() throws Exception {
        Recognizer.listener.onError(SpeechRecognizer.ERROR_SPEECH_TIMEOUT);
        assertFalse(listening());
        assertTrue(view.isListenScreenOpen());
    }

    @Test
    public void typingByHandPausesAndNothingIsWrittenTwice() throws Exception {
        Recognizer.listener.onPartialResults(words("hello"));
        ime.onListenKey();
        ime.onCharacterTyped(" ");
        assertFalse(listening());
        Recognizer.listener.onPartialResults(words("hello there"));   // too late
        Recognizer.listener.onResults(words("hello there"));
        Settle.now(ime);
        assertEquals("hello ", text());
        assertTrue(view.isListenScreenOpen());
    }

    @Test
    public void backToTheKeysAndANewFieldEndIt() throws Exception {
        Recognizer.listener.onPartialResults(words("hello"));
        ime.onListenClose();
        assertFalse(view.isListenScreenOpen() || listening());
        assertEquals("hello", text());
        ime.onVoiceInputRequested();
        openField(true);    // the app only reports its text again
        assertTrue(view.isListenScreenOpen() && listening());
        openField(false);
        assertFalse(view.isListenScreenOpen() || listening());
        ime.onVoiceInputRequested();
        ime.onFinishInputView(true);
        assertFalse(view.isListenScreenOpen() || listening());
    }
}
