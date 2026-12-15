package com.bbgboard.keyboard;

import android.os.Handler;
import android.os.Looper;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Talks to KLIPY's GIF API (klipy.com) — a single app-wide key, used for every user, so no
 * user ever has to sign up for or paste their own key. KLIPY's production key has no
 * call-rate limit, unlike GIPHY's which requires a paid plan for real (non-beta) usage.
 */
final class KlipyClient {

    private KlipyClient() {}

    static final String ERROR_MISSING_KEY =
            "GIF API key not configured — add a free KLIPY key in Settings";

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "bkey-gif-fetch");
        t.setUncaughtExceptionHandler(AppLogger.BACKGROUND_HANDLER);
        t.setDaemon(true);
        return t;
    });
    private static volatile Handler mainHandler;

    private static Handler mainHandler() {
        Handler h = mainHandler;
        if (h == null) {
            synchronized (KlipyClient.class) {
                h = mainHandler;
                if (h == null) {
                    h = new Handler(Looper.getMainLooper());
                    mainHandler = h;
                }
            }
        }
        return h;
    }

    static final class GifResult {
        final String previewUrl;
        final String fullUrl;
        GifResult(String previewUrl, String fullUrl) {
            this.previewUrl = previewUrl;
            this.fullUrl = fullUrl;
        }
    }

    interface Callback {
        void onResult(List<GifResult> results, String error);
    }

    /**
     * Resolves the active KLIPY key: user's custom key takes priority over BuildConfig.KLIPY_API_KEY.
     */
    static String resolveApiKey(String customKey) {
        return resolveApiKey(customKey, BuildConfig.KLIPY_API_KEY);
    }

    static String resolveApiKey(String customKey, String buildConfigKey) {
        if (customKey != null) {
            String trimmed = customKey.trim();
            if (!trimmed.isEmpty()) return trimmed;
        }
        if (buildConfigKey != null) {
            String trimmed = buildConfigKey.trim();
            if (!trimmed.isEmpty()) return trimmed;
        }
        return "";
    }

    static String buildTrendingUrl(String apiKey) {
        return "https://api.klipy.com/api/v1/" + enc(apiKey) + "/gifs/trending?per_page=60";
    }

    static String buildSearchUrl(String apiKey, String query) {
        return "https://api.klipy.com/api/v1/" + enc(apiKey) + "/gifs/search?per_page=60&q=" + enc(query);
    }

    static void trending(Callback cb) {
        trending("", cb);
    }

    static void trending(String customKey, Callback cb) {
        String key = resolveApiKey(customKey);
        if (key.isEmpty()) {
            postError(cb, ERROR_MISSING_KEY);
            return;
        }
        fetch(buildTrendingUrl(key), cb);
    }

    static void search(String query, Callback cb) {
        search("", query, cb);
    }

    static void search(String customKey, String query, Callback cb) {
        String key = resolveApiKey(customKey);
        if (key.isEmpty()) {
            postError(cb, ERROR_MISSING_KEY);
            return;
        }
        fetch(buildSearchUrl(key, query), cb);
    }

    private static String enc(String s) {
        try {
            return URLEncoder.encode(s == null ? "" : s, "UTF-8");
        } catch (Exception e) {
            return "";
        }
    }

    private static void fetch(String urlStr, Callback cb) {
        EXECUTOR.execute(() -> {
            HttpURLConnection conn = null;
            try {
                conn = (HttpURLConnection) new URL(urlStr).openConnection();
                conn.setConnectTimeout(8000);
                conn.setReadTimeout(10000);
                int code = conn.getResponseCode();
                InputStream in = code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream();
                StringBuilder sb = new StringBuilder();
                BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
                String line;
                while ((line = r.readLine()) != null) sb.append(line);
                r.close();
                if (code < 200 || code >= 300) {
                    postError(cb, "HTTP " + code);
                    return;
                }
                List<GifResult> out = parse(sb.toString());
                mainHandler().post(() -> cb.onResult(out, null));
            } catch (Exception e) {
                postError(cb, e.getMessage() == null ? "network error" : e.getMessage());
            } finally {
                if (conn != null) conn.disconnect();
            }
        });
    }

    private static void postError(Callback cb, String msg) {
        mainHandler().post(() -> cb.onResult(new ArrayList<>(), msg));
    }

    // KLIPY's response shape: {"result":true,"data":{"data":[{"id":..,"file":{
    //   "xs":{"gif":{"url":..,"width":..,"height":..,"size":..}, "webp":{...}, "jpg":{...}, "mp4":{...}, "webm":{...}},
    //   "sm":{...}, "md":{...}, "hd":{...}
    // }}, ...], "current_page":1, ...}}
    // We only ever read the ".gif" entries (sendGif()/GifDownloadCache need a real .gif file
    // to hand to other apps via content://), never webp/mp4/webm.
    private static List<GifResult> parse(String json) {
        List<GifResult> list = new ArrayList<>();
        try {
            JSONObject root = new JSONObject(json);
            if (!root.optBoolean("result", false)) return list;
            JSONObject dataWrap = root.optJSONObject("data");
            JSONArray data = dataWrap != null ? dataWrap.optJSONArray("data") : null;
            if (data == null) return list;
            for (int i = 0; i < data.length(); i++) {
                JSONObject item = data.optJSONObject(i);
                if (item == null) continue;
                JSONObject file = item.optJSONObject("file");
                if (file == null) continue;
                String previewUrl = gifUrl(file, "sm");
                String fullUrl = gifUrl(file, "md");
                if (fullUrl == null) fullUrl = gifUrl(file, "hd");
                if (previewUrl == null) previewUrl = fullUrl;
                if (fullUrl == null) fullUrl = previewUrl;
                if (previewUrl != null && fullUrl != null) {
                    list.add(new GifResult(previewUrl, fullUrl));
                }
            }
        } catch (Exception e) {
            AppLogger.log("KlipyClient", "parse()", e);
        }
        return list;
    }

    private static String gifUrl(JSONObject file, String size) {
        JSONObject tier = file.optJSONObject(size);
        if (tier == null) return null;
        JSONObject gif = tier.optJSONObject("gif");
        return gif != null ? gif.optString("url", null) : null;
    }
}
