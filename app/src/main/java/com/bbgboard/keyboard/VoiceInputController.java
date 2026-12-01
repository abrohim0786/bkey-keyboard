package com.bbgboard.keyboard;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import java.util.ArrayList;

final class VoiceInputController {

    interface Callback {

        void onPartial(String text);

        void onResult(String text);

        void onListeningChanged(boolean listening);

        void onError(String message);

        /** Voice loudness, 0 (quiet) to 1 (loud), for the listening ring. */
        void onLevel(float level);
    }

    /** Listening keeps going across pauses and only ends after this much silence. */
    private static final long SILENCE_STOP_MS = 10_000L;

    private final Context context;
    private final Callback callback;
    private SpeechRecognizer recognizer;
    private boolean listening = false;
    private String pendingLanguageTag = "en-US";
    // True while the user wants to keep talking: the recognizer ends itself after every short
    // pause, so it is started again until the user stops it or stays quiet for too long.
    private boolean keepListening = false;
    private long lastSpeechTime;
    private boolean roundActive = false; // the recognizer is running right now (not between rounds)
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable restart = () -> {
        if (keepListening && recognizer != null) startListening(pendingLanguageTag);
    };

    VoiceInputController(Context context, Callback callback) {
        this.context = context.getApplicationContext();
        this.callback = callback;
    }

    static boolean hasPermission(Context c) {
        return c.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
    }

    static boolean isAvailable(Context c) {
        return SpeechRecognizer.isRecognitionAvailable(c);
    }

    boolean isListening() { return listening; }

    void toggle(String languageTag) {
        if (listening) {
            keepListening = false;
            handler.removeCallbacks(restart);
            // Mid-round: stopping delivers the last words, then ends. Between rounds there is
            // nothing to deliver, so end right away.
            if (recognizer != null && roundActive) recognizer.stopListening();
            else setListening(false);
        } else {
            start(languageTag);
        }
    }

    void cancel() {
        keepListening = false;
        handler.removeCallbacks(restart);
        if (recognizer != null) recognizer.cancel();
        roundActive = false;
        setListening(false);
    }

    void destroy() {
        keepListening = false;
        handler.removeCallbacks(restart);
        if (recognizer != null) {
            recognizer.destroy();
            recognizer = null;
        }
        listening = false;
    }

    private void start(String languageTag) {
        pendingLanguageTag = languageTag;
        keepListening = true;
        lastSpeechTime = SystemClock.uptimeMillis();
        if (recognizer == null) {
            recognizer = SpeechRecognizer.createSpeechRecognizer(context);
            recognizer.setRecognitionListener(listener);
        }
        startListening(languageTag);
    }

    private void startListening(String languageTag) {
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag);
        intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
        intent.putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.getPackageName());
        setListening(true);
        try {
            roundActive = true;
            recognizer.startListening(intent);
        } catch (Exception e) {
            AppLogger.log("VoiceInputController", "startListening()", e);
            roundActive = false;
            keepListening = false;
            setListening(false);
        }
    }

    private void setListening(boolean value) {
        if (listening == value) return;
        listening = value;
        if (!value) callback.onLevel(0f);
        callback.onListeningChanged(value);
    }

    private static String firstResult(Bundle b) {
        if (b == null) return null;
        ArrayList<String> list = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        return (list == null || list.isEmpty()) ? null : list.get(0);
    }

    /** Starts the next round after a pause, unless the user has been quiet too long. */
    private boolean continueAfterPause() {
        if (!keepListening) return false;
        if (SystemClock.uptimeMillis() - lastSpeechTime >= SILENCE_STOP_MS) {
            keepListening = false;
            return false;
        }
        callback.onLevel(0f);
        handler.removeCallbacks(restart);
        handler.post(restart);
        return true;
    }

    private final RecognitionListener listener = new RecognitionListener() {
        @Override public void onReadyForSpeech(Bundle params) {}
        @Override public void onBeginningOfSpeech() { lastSpeechTime = SystemClock.uptimeMillis(); }
        @Override public void onRmsChanged(float rmsdB) {
            // Roughly -2 dB when quiet to 10 dB when talking.
            float level = (rmsdB + 2f) / 12f;
            callback.onLevel(level < 0f ? 0f : (level > 1f ? 1f : level));
        }
        @Override public void onBufferReceived(byte[] buffer) {}
        @Override public void onEndOfSpeech() {}
        @Override public void onEvent(int eventType, Bundle params) {}

        @Override
        public void onPartialResults(Bundle partialResults) {
            String text = firstResult(partialResults);
            if (text != null && !text.isEmpty()) {
                lastSpeechTime = SystemClock.uptimeMillis();
                callback.onPartial(text);
            }
        }

        @Override
        public void onResults(Bundle results) {
            roundActive = false;
            String text = firstResult(results);
            // Deliver the final text first: it replaces the partial text still being composed.
            // Stopping first would lock the partial text into the field and the final text
            // would then be added a second time ("hello hello").
            if (text != null && !text.isEmpty()) {
                lastSpeechTime = SystemClock.uptimeMillis();
                callback.onResult(text);
            }
            if (!continueAfterPause()) setListening(false);
        }

        @Override
        public void onError(int error) {
            roundActive = false;
            // A pause with nothing said ends the round with one of these; keep listening.
            if ((error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT)
                    && continueAfterPause()) return;
            keepListening = false;
            setListening(false);
            switch (error) {
                case SpeechRecognizer.ERROR_NO_MATCH:
                case SpeechRecognizer.ERROR_SPEECH_TIMEOUT:
                case SpeechRecognizer.ERROR_CLIENT:
                    callback.onError(null);
                    break;
                case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS:
                    callback.onError("Microphone permission is needed");
                    break;
                case SpeechRecognizer.ERROR_NETWORK:
                case SpeechRecognizer.ERROR_NETWORK_TIMEOUT:
                    callback.onError("No internet connection for voice typing");
                    break;
                default:
                    // Logged (not just shown generically) so the exact SpeechRecognizer
                    // error code -- and whether this was the on-device or online engine --
                    // shows up in the in-app error log instead of being a dead end.
                    AppLogger.log("VoiceInputController", "onError() code=" + error
                            + " lang=" + pendingLanguageTag, null);
                    callback.onError("Voice typing failed");
            }
        }
    };
}
