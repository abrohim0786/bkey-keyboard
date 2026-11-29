package com.bbgboard.keyboard;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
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
    }

    private final Context context;
    private final Callback callback;
    private SpeechRecognizer recognizer;
    private boolean listening = false;
    private String pendingLanguageTag = "en-US";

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
            if (recognizer != null) recognizer.stopListening();
        } else {
            start(languageTag);
        }
    }

    void cancel() {
        if (recognizer != null) recognizer.cancel();
        setListening(false);
    }

    void destroy() {
        if (recognizer != null) {
            recognizer.destroy();
            recognizer = null;
        }
        listening = false;
    }

    private void start(String languageTag) {
        pendingLanguageTag = languageTag;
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
        recognizer.startListening(intent);
    }

    private void setListening(boolean value) {
        if (listening == value) return;
        listening = value;
        callback.onListeningChanged(value);
    }

    private static String firstResult(Bundle b) {
        if (b == null) return null;
        ArrayList<String> list = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        return (list == null || list.isEmpty()) ? null : list.get(0);
    }

    private final RecognitionListener listener = new RecognitionListener() {
        @Override public void onReadyForSpeech(Bundle params) {}
        @Override public void onBeginningOfSpeech() {}
        @Override public void onRmsChanged(float rmsdB) {}
        @Override public void onBufferReceived(byte[] buffer) {}
        @Override public void onEndOfSpeech() {}
        @Override public void onEvent(int eventType, Bundle params) {}

        @Override
        public void onPartialResults(Bundle partialResults) {
            String text = firstResult(partialResults);
            if (text != null && !text.isEmpty()) callback.onPartial(text);
        }

        @Override
        public void onResults(Bundle results) {
            String text = firstResult(results);
            // Deliver the final text first: it replaces the partial text still being composed.
            // Stopping first would lock the partial text into the field and the final text
            // would then be added a second time ("hello hello").
            if (text != null && !text.isEmpty()) callback.onResult(text);
            setListening(false);
        }

        @Override
        public void onError(int error) {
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
