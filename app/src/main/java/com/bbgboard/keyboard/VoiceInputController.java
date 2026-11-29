package com.bbgboard.keyboard;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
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
    // Whether the current `recognizer` is the on-device (no-network) engine.
    // Needed so onError can tell apart "the offline model just doesn't cover
    // this language" (fall back to the regular online recognizer once) from
    // an online recognizer that genuinely has no network to work with.
    private boolean usingOnDevice = false;
    // How far down the list this try has gone, for every language alike:
    //   0 = the on-device engine (Android 12+, only if the device has one),
    //   1 = the regular recognizer asked to prefer a downloaded offline pack,
    //   2 = the regular recognizer over the internet.
    // A language the current step can't do (error 12 or 13) moves on to the next step; the
    // user only sees an error when the last step fails too.
    private int stage = 1;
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
        // A fresh start every time, so each language gets its own local try first (an earlier
        // fall-back to the internet for one language must not stick for the next).
        if (recognizer != null) {
            try { recognizer.destroy(); } catch (Exception ignored) {}
            recognizer = null;
        }
        // Local first: the on-device engine when the device has one (it never touches the
        // network), otherwise the regular recognizer asked to prefer an offline pack.
        usingOnDevice = Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(context);
        stage = usingOnDevice ? 0 : 1;
        recognizer = usingOnDevice
                ? SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
                : SpeechRecognizer.createSpeechRecognizer(context);
        recognizer.setRecognitionListener(listener);
        startListening(languageTag);
    }

    private void startListening(String languageTag) {
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag);
        intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
        intent.putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.getPackageName());
        // Asked for in the local steps only. With it set the regular recognizer can refuse a
        // language whose offline pack isn't downloaded (error 12/13); the last step leaves it
        // out so the internet is used instead.
        if (stage < 2) intent.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true);
        setListening(true);
        recognizer.startListening(intent);
    }

    private void fallBackToNextStage() {
        stage++;
        usingOnDevice = false;
        if (recognizer != null) {
            try { recognizer.destroy(); } catch (Exception ignored) {}
        }
        recognizer = SpeechRecognizer.createSpeechRecognizer(context);
        recognizer.setRecognitionListener(listener);
        startListening(pendingLanguageTag);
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
            if (stage < 2 && (error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED
                    || error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE)) {
                // The local step can't do this language: go on to the next step (the regular
                // recognizer, and last the internet) instead of showing an error.
                fallBackToNextStage();
                return;
            }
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
                            + " onDevice=" + usingOnDevice + " stage=" + stage
                            + " lang=" + pendingLanguageTag, null);
                    callback.onError("Voice typing failed");
            }
        }
    };
}
