package com.bbgboard.keyboard;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import java.util.ArrayList;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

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
    private static final long SILENCE_STOP_MS = 5_000L;

    private final Context context;
    private final Callback callback;
    private SpeechRecognizer recognizer;
    private boolean recognizerIsOnDevice = false;
    private boolean advancedVoiceTypingEnabled = true;
    private boolean offlineFallbackTried = false;
    private boolean listening = false;
    private String pendingLanguageTag = "en-US";
    private long lastSpeechTime;
    private final Handler handler = new Handler(Looper.getMainLooper());

    // One continuous session (Android 13+): the recognizer hands back each sentence as it is
    // finished and keeps listening, so it only beeps when it starts and when it ends.
    // This checks once a second for the silence limit, in case the engine doesn't end it.
    private final Runnable silenceCheck = new Runnable() {
        @Override public void run() {
            if (!listening) return;
            if (SystemClock.uptimeMillis() - lastSpeechTime >= SILENCE_STOP_MS) {
                requestStop();
            } else {
                handler.postDelayed(this, 1000L);
            }
        }
    };

    // If the engine never confirms the stop, end it anyway so the mic doesn't stay on.
    private final Runnable forceStop = () -> {
        if (!listening) return;
        if (recognizer != null) recognizer.cancel();
        setListening(false);
    };

    VoiceInputController(Context context, Callback callback) {
        this.context = context.getApplicationContext();
        this.callback = callback;
    }

    void setAdvancedVoiceTypingEnabled(boolean enabled) {
        if (this.advancedVoiceTypingEnabled == enabled) return;
        this.advancedVoiceTypingEnabled = enabled;
        // Recreate recognizer on next session so on-device vs standard mode matches the toggle.
        if (!listening && recognizer != null) {
            recognizer.destroy();
            recognizer = null;
            recognizerIsOnDevice = false;
        }
    }

    boolean isAdvancedVoiceTypingEnabled() {
        return advancedVoiceTypingEnabled;
    }

    /**
     * Pure-Java post-processor for Advanced Voice Typing:
     * delegates to {@link BkeyVoiceCleaner} to strip fillers, collapse stutters, resolve
     * spoken self-corrections (unless verbatim is enabled), capitalize, and punctuate cleanly.
     */
    static String formatVoiceTranscript(String raw, boolean atSentenceStart) {
        return BkeyVoiceCleaner.clean(raw, atSentenceStart, false);
    }

    static String formatVoiceTranscript(String raw, boolean atSentenceStart, boolean verbatim) {
        return BkeyVoiceCleaner.clean(raw, atSentenceStart, verbatim);
    }

    static boolean hasPermission(Context c) {
        return c.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
    }

    static boolean isAvailable(Context c) {
        if (Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(c)) {
            return true;
        }
        return SpeechRecognizer.isRecognitionAvailable(c);
    }

    boolean isListening() { return listening; }

    void toggle(String languageTag) {
        if (listening) {
            requestStop();
        } else {
            offlineFallbackTried = false;
            start(languageTag, advancedVoiceTypingEnabled);
        }
    }

    void cancel() {
        handler.removeCallbacks(silenceCheck);
        handler.removeCallbacks(forceStop);
        if (recognizer != null) recognizer.cancel();
        setListening(false);
    }

    void destroy() {
        handler.removeCallbacks(silenceCheck);
        handler.removeCallbacks(forceStop);
        if (recognizer != null) {
            recognizer.destroy();
            recognizer = null;
            recognizerIsOnDevice = false;
        }
        listening = false;
    }

    /** Stops gently: the last words heard are still delivered before it ends. */
    private void requestStop() {
        handler.removeCallbacks(silenceCheck);
        if (recognizer != null) recognizer.stopListening();
        handler.removeCallbacks(forceStop);
        handler.postDelayed(forceStop, 2500L);
    }

    private void ensureRecognizer(boolean preferOnDevice) {
        boolean wantOnDevice = preferOnDevice
                && Build.VERSION.SDK_INT >= 31
                && SpeechRecognizer.isOnDeviceRecognitionAvailable(context);
        if (recognizer != null && recognizerIsOnDevice != wantOnDevice) {
            recognizer.destroy();
            recognizer = null;
        }
        if (recognizer == null) {
            if (wantOnDevice && Build.VERSION.SDK_INT >= 31) {
                try {
                    recognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(context);
                    recognizerIsOnDevice = true;
                } catch (Throwable ignored) {
                    recognizer = SpeechRecognizer.createSpeechRecognizer(context);
                    recognizerIsOnDevice = false;
                }
            } else {
                recognizer = SpeechRecognizer.createSpeechRecognizer(context);
                recognizerIsOnDevice = false;
            }
            recognizer.setRecognitionListener(listener);
        }
    }

    private void start(String languageTag, boolean preferOfflineAndOnDevice) {
        pendingLanguageTag = languageTag;
        lastSpeechTime = SystemClock.uptimeMillis();
        ensureRecognizer(preferOfflineAndOnDevice);

        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag);
        intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
        intent.putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.getPackageName());
        intent.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, SILENCE_STOP_MS);
        if (preferOfflineAndOnDevice) {
            intent.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true);
        }
        if (Build.VERSION.SDK_INT >= 33) {
            intent.putExtra(RecognizerIntent.EXTRA_SEGMENTED_SESSION,
                    RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS);
            if (advancedVoiceTypingEnabled) {
                intent.putExtra(RecognizerIntent.EXTRA_ENABLE_FORMATTING,
                        RecognizerIntent.FORMATTING_OPTIMIZE_QUALITY);
            }
        }
        handler.removeCallbacks(forceStop);
        setListening(true);
        try {
            recognizer.startListening(intent);
            handler.removeCallbacks(silenceCheck);
            handler.postDelayed(silenceCheck, 1000L);
        } catch (Exception e) {
            if (preferOfflineAndOnDevice && !offlineFallbackTried) {
                offlineFallbackTried = true;
                start(languageTag, false);
                return;
            }
            AppLogger.log("VoiceInputController", "startListening()", e);
            setListening(false);
        }
    }

    private void setListening(boolean value) {
        if (listening == value) return;
        listening = value;
        if (!value) {
            handler.removeCallbacks(silenceCheck);
            handler.removeCallbacks(forceStop);
            callback.onLevel(0f);
        }
        callback.onListeningChanged(value);
    }

    private static String firstResult(Bundle b) {
        if (b == null) return null;
        ArrayList<String> list = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        return (list == null || list.isEmpty()) ? null : list.get(0);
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
            String text = listening ? firstResult(partialResults) : null;   // none after a cancel
            if (text != null && !text.isEmpty()) {
                lastSpeechTime = SystemClock.uptimeMillis();
                callback.onPartial(text);
            }
        }

        // Continuous session: one finished sentence; listening goes on.
        @Override
        public void onSegmentResults(Bundle segmentResults) {
            String text = listening ? firstResult(segmentResults) : null;
            if (text != null && !text.isEmpty()) {
                lastSpeechTime = SystemClock.uptimeMillis();
                callback.onResult(text);
            }
        }

        @Override
        public void onEndOfSegmentedSession() {
            setListening(false);
        }

        // A normal (not continuous) session: the engine didn't support it, so it ends here.
        @Override
        public void onResults(Bundle results) {
            String text = listening ? firstResult(results) : null;
            // Deliver the final text first: it replaces the partial text still being composed.
            // Stopping first would lock the partial text into the field and the final text
            // would then be added a second time ("hello hello").
            if (text != null && !text.isEmpty()) callback.onResult(text);
            setListening(false);
        }

        @Override
        public void onError(int error) {
            // If offline/on-device pack is missing for this language, seamlessly retry once online.
            boolean isLangUnavailable = Build.VERSION.SDK_INT >= 31
                    && (error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED
                    || error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE);
            boolean canRetryOnline = advancedVoiceTypingEnabled
                    && !offlineFallbackTried
                    && (isLangUnavailable || error == SpeechRecognizer.ERROR_CLIENT);
            if (canRetryOnline) {
                offlineFallbackTried = true;
                start(pendingLanguageTag, false);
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
                            + " onDevice=" + recognizerIsOnDevice
                            + " lang=" + pendingLanguageTag, null);
                    callback.onError("Voice typing failed");
            }
        }
    };
}
