package com.bbgboard.keyboard;

/**
 * Clean offline stub for lite (and play) flavors: keeps FOSS builds 100% free of ML Kit Translate.
 */
final class TranslateHelper {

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

    static boolean isSupported() {
        return false;
    }

    static String labelFor(String code) {
        for (int i = 0; i < LANG_CODES.length; i++) {
            if (LANG_CODES[i].equals(code)) return LANG_LABELS[i];
        }
        return "English";
    }

    void translate(String sourceCode, String targetCode, String text, Callback callback) {
        callback.onError("Install Full APK for live translation");
    }

    void close() {}
}
