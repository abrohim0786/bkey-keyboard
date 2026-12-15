package com.bbgboard.keyboard;

import com.google.mlkit.common.model.DownloadConditions;
import com.google.mlkit.nl.translate.TranslateLanguage;
import com.google.mlkit.nl.translate.Translation;
import com.google.mlkit.nl.translate.Translator;
import com.google.mlkit.nl.translate.TranslatorOptions;

/**
 * Unlimited live on-device Google ML Kit Translation helper for the {@code full} flavor.
 * Zero character limit, automatic compact language model download, and cached active Translator.
 */
final class BkeyTranslateHelper {

    interface Callback {
        void onDownloading();
        void onTranslated(String translatedText);
        void onError(String message);
    }

    static final String[] LANG_CODES = {
            "en", "hi", "bn", "ur", "ar", "es", "fr", "de", "ta", "te", "mr", "gu"
    };

    static final String[] LANG_LABELS = {
            "English", "Hindi", "Bengali", "Urdu", "Arabic", "Spanish",
            "French", "German", "Tamil", "Telugu", "Marathi", "Gujarati"
    };

    private Translator translator;
    private String activeSource = "";
    private String activeTarget = "";
    private boolean modelReady = false;
    private int requestToken = 0;

    static boolean isSupported() {
        return true;
    }

    static String labelFor(String code) {
        for (int i = 0; i < LANG_CODES.length; i++) {
            if (LANG_CODES[i].equals(code)) return LANG_LABELS[i];
        }
        return "English";
    }

    private static String mlKitCode(String code) {
        if (code == null) return TranslateLanguage.ENGLISH;
        switch (code) {
            case "hi": return TranslateLanguage.HINDI;
            case "bn": return TranslateLanguage.BENGALI;
            case "ur": return TranslateLanguage.URDU;
            case "ar": return TranslateLanguage.ARABIC;
            case "es": return TranslateLanguage.SPANISH;
            case "fr": return TranslateLanguage.FRENCH;
            case "de": return TranslateLanguage.GERMAN;
            case "ta": return TranslateLanguage.TAMIL;
            case "te": return TranslateLanguage.TELUGU;
            case "mr": return TranslateLanguage.MARATHI;
            case "gu": return TranslateLanguage.GUJARATI;
            case "en":
            default:
                return TranslateLanguage.ENGLISH;
        }
    }

    void translate(String sourceCode, String targetCode, final String text, final Callback callback) {
        if (callback == null) return;
        if (text == null || text.trim().isEmpty()) {
            callback.onTranslated("");
            return;
        }
        if (sourceCode != null && sourceCode.equals(targetCode)) {
            callback.onTranslated(text);
            return;
        }
        final int token = ++requestToken;
        final String src = mlKitCode(sourceCode);
        final String dst = mlKitCode(targetCode);

        if (translator == null || !src.equals(activeSource) || !dst.equals(activeTarget)) {
            closeTranslator();
            TranslatorOptions opts = new TranslatorOptions.Builder()
                    .setSourceLanguage(src)
                    .setTargetLanguage(dst)
                    .build();
            translator = Translation.getClient(opts);
            activeSource = src;
            activeTarget = dst;
            modelReady = false;
        }

        final Translator active = translator;
        if (modelReady) {
            runTranslate(active, text, token, callback);
            return;
        }

        callback.onDownloading();
        DownloadConditions conditions = new DownloadConditions.Builder().build();
        active.downloadModelIfNeeded(conditions)
                .addOnSuccessListener(unused -> {
                    if (token != requestToken) return;
                    modelReady = true;
                    runTranslate(active, text, token, callback);
                })
                .addOnFailureListener(e -> {
                    if (token != requestToken) return;
                    callback.onError("Download failed (check internet)");
                });
    }

    private void runTranslate(Translator active, String text, final int token, final Callback callback) {
        active.translate(text)
                .addOnSuccessListener(translated -> {
                    if (token != requestToken) return;
                    callback.onTranslated(translated == null ? text : translated);
                })
                .addOnFailureListener(e -> {
                    if (token != requestToken) return;
                    callback.onError("Translation failed");
                });
    }

    private void closeTranslator() {
        if (translator != null) {
            try {
                translator.close();
            } catch (Throwable ignored) {}
            translator = null;
        }
        modelReady = false;
    }

    void close() {
        requestToken++;
        closeTranslator();
    }
}
