package com.bbgboard.keyboard;

/**
 * No-op stub for {@code lite} and {@code play} flavors (zero Google ML Kit dependencies).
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
        if (callback != null) {
            callback.onError("On-device Translate requires the full build");
        }
    }

    void close() {}
}
