package com.bbgboard.keyboard;

import android.os.Handler;
import android.os.Looper;
import org.json.JSONObject;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Translation for bkey Plus through MyMemory's free API (mymemory.translated.net): no key and
 * no sign-up, a daily allowance per network address. Only the text the user types into the
 * keyboard's translate field is sent, and only while that field is open.
 */
final class TranslateClient {

    private TranslateClient() {}

    static final int OK = 0;
    static final int ERROR_NETWORK = 1;
    static final int ERROR_LIMIT = 2;
    static final int ERROR_FAILED = 3;

    /** MyMemory takes at most 500 bytes of text in one request. */
    static final int MAX_BYTES = 500;

    interface Callback {
        void onResult(String translation, int error);
    }

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "bkey-translate");
        t.setUncaughtExceptionHandler(AppLogger.BACKGROUND_HANDLER);
        t.setDaemon(true);
        return t;
    });
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    /** Every keyboard language, as MyMemory names it. */
    static String apiCode(String lang) {
        if (KeyboardPreferences.LANG_PT.equals(lang)) return "pt-PT";
        if (KeyboardPreferences.LANG_PT_BR.equals(lang)) return "pt-BR";
        if (KeyboardPreferences.LANG_FIL.equals(lang)) return "tl";
        return lang;
    }

    static boolean fitsOneRequest(String text) {
        return text.getBytes(StandardCharsets.UTF_8).length <= MAX_BYTES;
    }

    static void translate(String text, String from, String to, Callback cb) {
        final String url = "https://api.mymemory.translated.net/get?q=" + enc(text)
                + "&langpair=" + enc(apiCode(from) + "|" + apiCode(to));
        EXECUTOR.execute(() -> {
            HttpURLConnection conn = null;
            try {
                conn = (HttpURLConnection) new URL(url).openConnection();
                conn.setConnectTimeout(8000);
                conn.setReadTimeout(10000);
                int code = conn.getResponseCode();
                InputStream in = code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream();
                String body = in == null ? "" : read(in);
                if (code == 429) {
                    post(cb, null, ERROR_LIMIT);
                    return;
                }
                if (code < 200 || code >= 300) {
                    post(cb, null, ERROR_FAILED);
                    return;
                }
                parse(body, cb);
            } catch (java.io.IOException e) {
                post(cb, null, ERROR_NETWORK);
            } catch (Exception e) {
                AppLogger.log("TranslateClient", "translate()", e);
                post(cb, null, ERROR_FAILED);
            } finally {
                if (conn != null) conn.disconnect();
            }
        });
    }

    // {"responseData":{"translatedText":"..","match":0.85},"quotaFinished":false,
    //  "responseStatus":200,"matches":[{"translation":"..","created-by":"MT!",..},..]}
    // The status can come as a number or as a string. A spent allowance or a refused request
    // still answers 200 with a capitalised notice in place of the translation.
    private static void parse(String json, Callback cb) throws Exception {
        JSONObject root = new JSONObject(json);
        int status = root.optInt("responseStatus", -1);
        if (status == -1) {
            try { status = Integer.parseInt(root.optString("responseStatus", "").trim()); } catch (Exception ignored) {}
        }
        if (root.optBoolean("quotaFinished", false) || status == 429) {
            post(cb, null, ERROR_LIMIT);
            return;
        }
        JSONObject data = root.optJSONObject("responseData");
        String out = data != null ? data.optString("translatedText", "") : "";
        if (status != 200 || out.isEmpty()) {
            post(cb, null, ERROR_FAILED);
            return;
        }
        String upper = out.toUpperCase(java.util.Locale.ROOT);
        if (upper.startsWith("MYMEMORY WARNING")) {
            post(cb, null, ERROR_LIMIT);
            return;
        }
        if (upper.startsWith("QUERY LENGTH LIMIT") || upper.startsWith("PLEASE SELECT")
                || upper.startsWith("INVALID LANGUAGE") || upper.startsWith("NO QUERY SPECIFIED")) {
            post(cb, null, ERROR_FAILED);
            return;
        }
        post(cb, decode(out).trim(), OK);
    }

    /** MyMemory sends some characters as HTML entities (&#39; &quot; &amp;). */
    private static String decode(String s) {
        if (s.indexOf('&') < 0) return s;
        return android.text.Html.fromHtml(s, android.text.Html.FROM_HTML_MODE_LEGACY).toString();
    }

    private static String read(InputStream in) throws java.io.IOException {
        StringBuilder sb = new StringBuilder();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) sb.append(line);
        }
        return sb.toString();
    }

    private static String enc(String s) {
        try {
            return URLEncoder.encode(s, "UTF-8");
        } catch (Exception e) {
            return "";
        }
    }

    private static void post(Callback cb, String text, int error) {
        MAIN.post(() -> cb.onResult(text, error));
    }
}
