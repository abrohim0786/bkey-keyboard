package com.bbgboard.keyboard;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Build;

import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.common.model.DownloadConditions;
import com.google.mlkit.nl.translate.TranslateLanguage;
import com.google.mlkit.nl.translate.Translation;
import com.google.mlkit.nl.translate.Translator;
import com.google.mlkit.nl.translate.TranslatorOptions;

import org.json.JSONArray;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import javax.net.ssl.HttpsURLConnection;

/**
 * Unlimited live translation helper for the {@code full} flavor.
 * Supports Auto Detect + 100+ languages with zero character limit via automatic chunking:
 *   1. Online: lightweight HTTPS translation (+ optional Gemini AI fallback) for all 100+ languages.
 *   2. Offline / ML Kit fallback: on-device Google ML Kit Translation for all 59 supported offline languages.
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

    private static final int MAX_CHUNK_CHARS = 450;

    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "bkey-translate");
        t.setUncaughtExceptionHandler(AppLogger.BACKGROUND_HANDLER);
        t.setDaemon(true);
        return t;
    });

    private Translator translator;
    private String activeMlSource = "";
    private String activeMlTarget = "";
    private volatile int requestToken = 0;

    static boolean isSupported() {
        return true;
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

    static String mlKitCodeOrNull(String code) {
        if (code == null) return null;
        switch (code) {
            case "af": return TranslateLanguage.AFRIKAANS;
            case "sq": return TranslateLanguage.ALBANIAN;
            case "ar": return TranslateLanguage.ARABIC;
            case "be": return TranslateLanguage.BELARUSIAN;
            case "bn": return TranslateLanguage.BENGALI;
            case "bg": return TranslateLanguage.BULGARIAN;
            case "ca": return TranslateLanguage.CATALAN;
            case "zh-CN":
            case "zh": return TranslateLanguage.CHINESE;
            case "hr": return TranslateLanguage.CROATIAN;
            case "cs": return TranslateLanguage.CZECH;
            case "da": return TranslateLanguage.DANISH;
            case "nl": return TranslateLanguage.DUTCH;
            case "en": return TranslateLanguage.ENGLISH;
            case "eo": return TranslateLanguage.ESPERANTO;
            case "et": return TranslateLanguage.ESTONIAN;
            case "fi": return TranslateLanguage.FINNISH;
            case "fr": return TranslateLanguage.FRENCH;
            case "gl": return TranslateLanguage.GALICIAN;
            case "ka": return TranslateLanguage.GEORGIAN;
            case "de": return TranslateLanguage.GERMAN;
            case "el": return TranslateLanguage.GREEK;
            case "gu": return TranslateLanguage.GUJARATI;
            case "ht": return TranslateLanguage.HAITIAN_CREOLE;
            case "he": return TranslateLanguage.HEBREW;
            case "hi": return TranslateLanguage.HINDI;
            case "hu": return TranslateLanguage.HUNGARIAN;
            case "is": return TranslateLanguage.ICELANDIC;
            case "id": return TranslateLanguage.INDONESIAN;
            case "ga": return TranslateLanguage.IRISH;
            case "it": return TranslateLanguage.ITALIAN;
            case "ja": return TranslateLanguage.JAPANESE;
            case "kn": return TranslateLanguage.KANNADA;
            case "ko": return TranslateLanguage.KOREAN;
            case "lv": return TranslateLanguage.LATVIAN;
            case "lt": return TranslateLanguage.LITHUANIAN;
            case "mk": return TranslateLanguage.MACEDONIAN;
            case "ms": return TranslateLanguage.MALAY;
            case "mt": return TranslateLanguage.MALTESE;
            case "mr": return TranslateLanguage.MARATHI;
            case "no": return TranslateLanguage.NORWEGIAN;
            case "fa": return TranslateLanguage.PERSIAN;
            case "pl": return TranslateLanguage.POLISH;
            case "pt": return TranslateLanguage.PORTUGUESE;
            case "ro": return TranslateLanguage.ROMANIAN;
            case "ru": return TranslateLanguage.RUSSIAN;
            case "sk": return TranslateLanguage.SLOVAK;
            case "sl": return TranslateLanguage.SLOVENIAN;
            case "es": return TranslateLanguage.SPANISH;
            case "sw": return TranslateLanguage.SWAHILI;
            case "sv": return TranslateLanguage.SWEDISH;
            case "tl": return TranslateLanguage.TAGALOG;
            case "ta": return TranslateLanguage.TAMIL;
            case "te": return TranslateLanguage.TELUGU;
            case "th": return TranslateLanguage.THAI;
            case "tr": return TranslateLanguage.TURKISH;
            case "uk": return TranslateLanguage.UKRAINIAN;
            case "ur": return TranslateLanguage.URDU;
            case "vi": return TranslateLanguage.VIETNAMESE;
            case "cy": return TranslateLanguage.WELSH;
            default: return null;
        }
    }

    void translate(String sourceCode, String targetCode, final String text, final Callback callback) {
        translate(null, sourceCode, targetCode, text, callback);
    }

    void translate(final Context context, String sourceCode, String targetCode, final String text, final Callback callback) {
        if (callback == null) return;
        if (text == null || text.trim().isEmpty()) {
            callback.onTranslated("");
            return;
        }
        final String src = (sourceCode == null || sourceCode.trim().isEmpty()) ? "auto" : sourceCode.trim();
        final String dst = normalizeTargetCode(targetCode);
        if (src.equalsIgnoreCase(dst)) {
            callback.onTranslated(text);
            return;
        }

        final int token = ++requestToken;
        final Context appCtx = context != null ? context.getApplicationContext() : null;

        executor.execute(() -> {
            if (token != requestToken) return;
            try {
                boolean online = isNetworkAvailable(appCtx);
                String mlSrc = mlKitCodeOrNull(src);
                String mlDst = mlKitCodeOrNull(dst);

                if (online) {
                    String webOut = translateOnlineChunked(src, dst, text, token);
                    if (token != requestToken) return;
                    if (webOut != null) {
                        callback.onTranslated(webOut);
                        return;
                    }
                    // Fallback 1: Gemini AI if user configured an API key
                    if (appCtx != null) {
                        String geminiKey = new KeyboardPreferences(appCtx).getGeminiApiKey();
                        if (!geminiKey.isEmpty()) {
                            String geminiOut = WritingToolsEngine.translateWithGeminiSync(
                                    geminiKey, labelFor(src), labelFor(dst), text);
                            if (token != requestToken) return;
                            if (geminiOut != null && !geminiOut.isEmpty()) {
                                callback.onTranslated(geminiOut);
                                return;
                            }
                        }
                    }
                }

                // Fallback / Offline: ML Kit on-device translation for supported language pairs
                if (mlSrc != null && mlDst != null) {
                    String mlOut = translateWithMlKitChunked(mlSrc, mlDst, text, token, callback);
                    if (token != requestToken) return;
                    if (mlOut != null) {
                        callback.onTranslated(mlOut);
                        return;
                    }
                    callback.onError(online
                            ? "Translation failed (check internet)"
                            : "Offline model not ready (connect to download)");
                    return;
                }

                callback.onError(online
                        ? "Translation failed (check internet)"
                        : "Internet needed for " + labelFor("auto".equals(src) ? dst : src));
            } catch (Throwable t) {
                AppLogger.log("BkeyTranslateHelper", "translate()", t);
                if (token == requestToken) {
                    callback.onError("Translation failed");
                }
            }
        });
    }

    private String translateOnlineChunked(String src, String dst, String text, int token) {
        List<String> chunks = splitIntoChunks(text, MAX_CHUNK_CHARS);
        StringBuilder out = new StringBuilder(text.length() + 32);
        for (int i = 0; i < chunks.size(); i++) {
            if (token != requestToken) return null;
            String chunk = chunks.get(i);
            if (chunk.trim().isEmpty()) {
                out.append(chunk);
                continue;
            }
            String translated = callGoogleTranslateHttp(src, dst, chunk);
            if (translated == null) return null;
            out.append(translated);
        }
        return out.toString();
    }

    private synchronized String translateWithMlKitChunked(String mlSrc, String mlDst, String text, int token, Callback callback) {
        try {
            if (translator == null || !mlSrc.equals(activeMlSource) || !mlDst.equals(activeMlTarget)) {
                closeTranslator();
                TranslatorOptions opts = new TranslatorOptions.Builder()
                        .setSourceLanguage(mlSrc)
                        .setTargetLanguage(mlDst)
                        .build();
                translator = Translation.getClient(opts);
                activeMlSource = mlSrc;
                activeMlTarget = mlDst;
            }
            callback.onDownloading();
            DownloadConditions conditions = new DownloadConditions.Builder().build();
            Tasks.await(translator.downloadModelIfNeeded(conditions));
            if (token != requestToken) return null;

            List<String> chunks = splitIntoChunks(text, MAX_CHUNK_CHARS);
            StringBuilder out = new StringBuilder(text.length() + 32);
            for (int i = 0; i < chunks.size(); i++) {
                if (token != requestToken) return null;
                String chunk = chunks.get(i);
                if (chunk.trim().isEmpty()) {
                    out.append(chunk);
                } else {
                    String piece = Tasks.await(translator.translate(chunk));
                    out.append(piece != null ? piece : chunk);
                }
            }
            return out.toString();
        } catch (Throwable t) {
            AppLogger.log("BkeyTranslateHelper", "translateWithMlKitChunked()", t);
            return null;
        }
    }

    private static String callGoogleTranslateHttp(String src, String dst, String chunk) {
        HttpsURLConnection conn = null;
        try {
            String query = "https://translate.googleapis.com/translate_a/single?client=gtx"
                    + "&sl=" + URLEncoder.encode(src, "UTF-8")
                    + "&tl=" + URLEncoder.encode(dst, "UTF-8")
                    + "&dt=t&q=" + URLEncoder.encode(chunk, "UTF-8");
            conn = (HttpsURLConnection) new URL(query).openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(7000);
            conn.setReadTimeout(9000);
            conn.setRequestProperty("User-Agent", "Mozilla/5.0");

            int code = conn.getResponseCode();
            if (code < 200 || code >= 300) return null;

            InputStream is = conn.getInputStream();
            StringBuilder sb = new StringBuilder();
            try (BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null) sb.append(line);
            }
            JSONArray root = new JSONArray(sb.toString());
            JSONArray sentences = root.optJSONArray(0);
            if (sentences == null) return null;
            StringBuilder translated = new StringBuilder();
            for (int i = 0; i < sentences.length(); i++) {
                JSONArray seg = sentences.optJSONArray(i);
                if (seg != null && !seg.isNull(0)) {
                    translated.append(seg.optString(0, ""));
                }
            }
            return translated.length() > 0 ? translated.toString() : chunk;
        } catch (Throwable t) {
            AppLogger.log("BkeyTranslateHelper", "callGoogleTranslateHttp()", t);
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    static List<String> splitIntoChunks(String text, int maxLen) {
        List<String> chunks = new ArrayList<>();
        if (text == null || text.isEmpty()) return chunks;
        int n = text.length();
        int start = 0;
        while (start < n) {
            if (n - start <= maxLen) {
                chunks.add(text.substring(start));
                break;
            }
            int limit = start + maxLen;
            int split = -1;
            // Prefer newline boundary first
            for (int i = limit; i > start + maxLen / 2; i--) {
                if (text.charAt(i - 1) == '\n') {
                    split = i;
                    break;
                }
            }
            // Then sentence punctuation
            if (split < 0) {
                for (int i = limit; i > start + maxLen / 2; i--) {
                    char c = text.charAt(i - 1);
                    if (c == '.' || c == '!' || c == '?' || c == '।' || c == '؟' || c == '۔' || c == '。') {
                        split = i;
                        break;
                    }
                }
            }
            // Then whitespace
            if (split < 0) {
                for (int i = limit; i > start + maxLen / 3; i--) {
                    if (Character.isWhitespace(text.charAt(i - 1))) {
                        split = i;
                        break;
                    }
                }
            }
            if (split <= start) split = limit;
            chunks.add(text.substring(start, split));
            start = split;
        }
        return chunks;
    }

    private static boolean isNetworkAvailable(Context context) {
        if (context == null) return true;
        try {
            ConnectivityManager cm = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return true;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                Network net = cm.getActiveNetwork();
                if (net == null) return false;
                NetworkCapabilities caps = cm.getNetworkCapabilities(net);
                return caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
            } else {
                android.net.NetworkInfo ni = cm.getActiveNetworkInfo();
                return ni != null && ni.isConnected();
            }
        } catch (Throwable ignored) {
            return true;
        }
    }

    private synchronized void closeTranslator() {
        if (translator != null) {
            try {
                translator.close();
            } catch (Throwable ignored) {}
            translator = null;
        }
        activeMlSource = "";
        activeMlTarget = "";
    }

    void close() {
        requestToken++;
        executor.execute(this::closeTranslator);
    }
}
