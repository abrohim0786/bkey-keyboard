package com.bbgboard.keyboard;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;

import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;

import java.util.concurrent.atomic.AtomicReference;

/**
 * On-device Camera OCR helper for the {@code full} flavor using Google ML Kit Text Recognition.
 * Captures an image via {@link BkeyCameraOcrActivity} and delivers recognized text back to the IME
 * without any network calls or cloud uploads.
 */
final class BkeyCameraOcrHelper {

    interface Callback {
        void onTextRecognized(String text);
        void onError(String message);
    }

    private static final AtomicReference<String> PENDING_TEXT = new AtomicReference<>(null);
    private static volatile Handler mainHandler;

    private static Handler mainHandler() {
        Handler h = mainHandler;
        if (h == null) {
            synchronized (BkeyCameraOcrHelper.class) {
                h = mainHandler;
                if (h == null) {
                    h = new Handler(Looper.getMainLooper());
                    mainHandler = h;
                }
            }
        }
        return h;
    }

    private BkeyCameraOcrHelper() {}

    static boolean isSupported() {
        return true;
    }

    static boolean launchCameraOcr(Context context) {
        if (context == null) return false;
        try {
            Intent intent = new Intent(context, BkeyCameraOcrActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION);
            context.startActivity(intent);
            return true;
        } catch (Throwable t) {
            AppLogger.log("BkeyCameraOcrHelper", "launchCameraOcr()", t);
            return false;
        }
    }

    static void deliverRecognizedText(String text) {
        if (text == null) return;
        String cleaned = cleanRecognizedText(text);
        if (!cleaned.isEmpty()) {
            PENDING_TEXT.set(cleaned);
        }
    }

    /**
     * Atomically consumes and clears any text recognized from the last camera scan so the IME
     * inserts it immediately when focus returns to the active editor.
     */
    static String consumePendingText() {
        return PENDING_TEXT.getAndSet(null);
    }

    static String cleanRecognizedText(String raw) {
        if (raw == null) return "";
        String normalized = raw.replace("\r\n", "\n").replace('\r', '\n').trim();
        // Collapse excessive blank lines while preserving natural line breaks.
        normalized = normalized.replaceAll("[ \\t]+", " ");
        normalized = normalized.replaceAll("\\n{3,}", "\n\n");
        return normalized.trim();
    }

    static void recognizeFromUri(Context context, Uri imageUri, Callback callback) {
        if (context == null || imageUri == null || callback == null) return;
        try {
            InputImage image = InputImage.fromFilePath(context.getApplicationContext(), imageUri);
            TextRecognizer recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
            recognizer.process(image)
                    .addOnSuccessListener(visionText -> {
                        try { recognizer.close(); } catch (Throwable ignored) {}
                        String text = visionText != null ? cleanRecognizedText(visionText.getText()) : "";
                        mainHandler().post(() -> {
                            if (text.isEmpty()) {
                                callback.onError("No text detected in photo");
                            } else {
                                callback.onTextRecognized(text);
                            }
                        });
                    })
                    .addOnFailureListener(e -> {
                        try { recognizer.close(); } catch (Throwable ignored) {}
                        AppLogger.log("BkeyCameraOcrHelper", "recognizeFromUri()", e);
                        mainHandler().post(() -> callback.onError("Could not read text from photo"));
                    });
        } catch (Throwable t) {
            AppLogger.log("BkeyCameraOcrHelper", "InputImage.fromFilePath()", t);
            mainHandler().post(() -> callback.onError("Could not open captured image"));
        }
    }
}
