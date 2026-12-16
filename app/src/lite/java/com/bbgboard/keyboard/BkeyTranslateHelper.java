package com.bbgboard.keyboard;

import android.content.Context;

/**
 * No-op stub for {@code lite} and {@code play} flavors (zero Google ML Kit or network dependencies).
 */
final class BkeyTranslateHelper {

    interface Callback {
        void onDownloading();
        void onTranslated(String translatedText);
        void onError(String message);
    }

    static final String[] LANG_CODES = {
            "auto",
            "en", "hi", "bn", "ur", "ar", "es", "fr", "de", "ta", "te", "mr", "gu",
            "pa", "ml", "kn", "or", "as", "ne", "si", "my", "bho", "sa",
            "af", "sq", "am", "hy", "az", "eu", "be", "bs", "bg", "ca", "ceb", "ny",
            "zh-CN", "zh-TW", "co", "hr", "cs", "da", "nl", "eo", "et", "tl", "fi", "fy",
            "gl", "ka", "el", "ht", "ha", "haw", "he", "hmn", "hu", "is", "ig", "id", "ga",
            "it", "ja", "jv", "kk", "km", "rw", "ko", "ku", "ky", "lo", "la", "lv", "lt",
            "lb", "mk", "mg", "ms", "mt", "mi", "mn", "no", "ps", "fa", "pl", "pt", "ro",
            "ru", "sm", "gd", "sr", "st", "sn", "sd", "sk", "sl", "so", "su", "sw", "sv",
            "tg", "tt", "th", "tr", "tk", "uk", "ug", "uz", "vi", "cy", "xh", "yi", "yo", "zu"
    };

    static final String[] LANG_LABELS = {
            "Auto Detect",
            "English", "Hindi", "Bengali", "Urdu", "Arabic", "Spanish", "French", "German", "Tamil", "Telugu", "Marathi", "Gujarati",
            "Punjabi", "Malayalam", "Kannada", "Odia", "Assamese", "Nepali", "Sinhala", "Burmese", "Bhojpuri", "Sanskrit",
            "Afrikaans", "Albanian", "Amharic", "Armenian", "Azerbaijani", "Basque", "Belarusian", "Bosnian", "Bulgarian", "Catalan", "Cebuano", "Chichewa",
            "Chinese (Simplified)", "Chinese (Traditional)", "Corsican", "Croatian", "Czech", "Danish", "Dutch", "Esperanto", "Estonian", "Filipino / Tagalog", "Finnish", "Frisian",
            "Galician", "Georgian", "Greek", "Haitian Creole", "Hausa", "Hawaiian", "Hebrew", "Hmong", "Hungarian", "Icelandic", "Igbo", "Indonesian", "Irish",
            "Italian", "Japanese", "Javanese", "Kazakh", "Khmer", "Kinyarwanda", "Korean", "Kurdish", "Kyrgyz", "Lao", "Latin", "Latvian", "Lithuanian",
            "Luxembourgish", "Macedonian", "Malagasy", "Malay", "Maltese", "Maori", "Mongolian", "Norwegian", "Pashto", "Persian", "Polish", "Portuguese", "Romanian",
            "Russian", "Samoan", "Scots Gaelic", "Serbian", "Sesotho", "Shona", "Sindhi", "Slovak", "Slovenian", "Somali", "Sundanese", "Swahili", "Swedish",
            "Tajik", "Tatar", "Thai", "Turkish", "Turkmen", "Ukrainian", "Uyghur", "Uzbek", "Vietnamese", "Welsh", "Xhosa", "Yiddish", "Yoruba", "Zulu"
    };

    static boolean isSupported() {
        return false;
    }

    static String labelFor(String code) {
        if (code == null) return "English";
        for (int i = 0; i < LANG_CODES.length; i++) {
            if (LANG_CODES[i].equalsIgnoreCase(code)) return LANG_LABELS[i];
        }
        return "English";
    }

    static String normalizeTargetCode(String code) {
        if (code == null || code.trim().isEmpty() || "auto".equalsIgnoreCase(code.trim())) {
            return "en";
        }
        return code.trim();
    }

    void translate(String sourceCode, String targetCode, String text, Callback callback) {
        translate(null, sourceCode, targetCode, text, callback);
    }

    void translate(Context context, String sourceCode, String targetCode, String text, Callback callback) {
        if (callback != null) {
            callback.onError("Live Translate requires the full build");
        }
    }

    void close() {}
}
