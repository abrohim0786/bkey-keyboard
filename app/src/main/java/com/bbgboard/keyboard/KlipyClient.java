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
import java.util.function.BooleanSupplier;

/**
 * Talks to KLIPY's GIF API (klipy.com) — a single app-wide key, used for every user, so no
 * user ever has to sign up for or paste their own key. KLIPY's production key has no
 * call-rate limit, unlike GIPHY's which requires a paid plan for real (non-beta) usage.
 */
final class KlipyClient {

    private KlipyClient() {}

    // Supplied by BuildConfig (app/build.gradle), itself read from the gitignored
    // app/klipy.properties -- written by CI from a GitHub Actions secret. Never put the
    // literal key back here: this file is in a public repo, so a hardcoded string is
    // visible to anyone browsing the source. The key was rotated on KLIPY's side after
    // the old one briefly existed in source history, so the old value is now dead.
    private static final String API_KEY = BuildConfig.KLIPY_API_KEY;

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "bkey-gif-fetch");
        t.setUncaughtExceptionHandler(AppLogger.BACKGROUND_HANDLER);
        t.setDaemon(true);
        return t;
    });
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final String BASE = "https://api.klipy.com/api/v1/" + API_KEY + "/gifs/";
    private static final String STICKERS = "https://api.klipy.com/api/v1/" + API_KEY + "/stickers/";

    static final class GifResult {
        final String previewUrl;
        final String fullUrl;
        /** The preview's size in pixels, 0 when unknown (shown square then). */
        final int width;
        final int height;
        GifResult(String previewUrl, String fullUrl, int width, int height) {
            this.previewUrl = previewUrl;
            this.fullUrl = fullUrl;
            this.width = width;
            this.height = height;
        }
    }

    /** Only content rated for everyone (KLIPY's ratings: g, pg, pg-13, r), in GIFs and stickers alike. */
    static final String RATING = "g";

    interface Callback {
        void onResult(List<GifResult> results, String error);
    }

    /** KLIPY's most items in one page; further items come page by page (page starts at 1). */
    static final int PER_PAGE = 50;

    static void trending(int page, Callback cb) {
        fetch(BASE + "trending?per_page=" + PER_PAGE + "&page=" + page + "&rating=" + RATING, cb);
    }

    static void search(String query, int page, Callback cb) {
        fetch(BASE + "search?per_page=" + PER_PAGE + "&page=" + page + "&rating=" + RATING + "&q=" + enc(query), cb);
    }

    /** The first few GIFs for words still being typed; skipped when they have changed by its turn. */
    static void searchFew(String query, int count, BooleanSupplier wanted, Callback cb) {
        fetchJson(BASE + "search?per_page=" + count + "&page=1&rating=" + RATING + "&q=" + enc(query), KlipyClient::parse, wanted, cb::onResult);
    }

    /** The same for stickers. */
    static void searchFewStickers(String query, int count, BooleanSupplier wanted, StickerCallback cb) {
        fetchJson(STICKERS + "search?per_page=" + count + "&page=1&rating=" + RATING + "&q=" + enc(query), KlipyClient::parseStickers, wanted, cb::onResult);
    }

    /** A KLIPY sticker: an animated preview for the grid, and the files it can be sent as. */
    static final class StickerResult {
        final String previewUrl;
        final String webpUrl;
        final String pngUrl;
        final String gifUrl;
        StickerResult(String previewUrl, String webpUrl, String pngUrl, String gifUrl) {
            this.previewUrl = previewUrl;
            this.webpUrl = webpUrl;
            this.pngUrl = pngUrl;
            this.gifUrl = gifUrl;
        }
        /** The same sticker, whatever file is used to send it. */
        String key() {
            return previewUrl;
        }
    }

    interface StickerCallback {
        void onResult(List<StickerResult> results, String error);
    }

    static void trendingStickers(int page, StickerCallback cb) {
        fetchJson(STICKERS + "trending?per_page=" + PER_PAGE + "&page=" + page + "&rating=" + RATING, json -> parseStickers(json), cb::onResult);
    }

    static void searchStickers(String query, int page, StickerCallback cb) {
        fetchJson(STICKERS + "search?per_page=" + PER_PAGE + "&page=" + page + "&rating=" + RATING + "&q=" + enc(query), json -> parseStickers(json), cb::onResult);
    }

    private static String enc(String s) {
        try {
            return URLEncoder.encode(s == null ? "" : s, "UTF-8");
        } catch (Exception e) {
            return "";
        }
    }

    private static void fetch(String urlStr, Callback cb) {
        fetchJson(urlStr, KlipyClient::parse, cb::onResult);
    }

    private interface Parser<T> {
        List<T> parse(String json);
    }

    private interface Done<T> {
        void onResult(List<T> results, String error);
    }

    private static <T> void fetchJson(String urlStr, Parser<T> parser, Done<T> cb) {
        fetchJson(urlStr, parser, () -> true, cb);
    }

    private static <T> void fetchJson(String urlStr, Parser<T> parser, BooleanSupplier wanted, Done<T> cb) {
        EXECUTOR.execute(() -> {
            if (!wanted.getAsBoolean()) return;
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
                List<T> out = parser.parse(sb.toString());
                MAIN.post(() -> cb.onResult(out, null));
            } catch (Exception e) {
                postError(cb, e.getMessage() == null ? "network error" : e.getMessage());
            } finally {
                if (conn != null) conn.disconnect();
            }
        });
    }

    private static <T> void postError(Done<T> cb, String msg) {
        MAIN.post(() -> cb.onResult(new ArrayList<>(), msg));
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
                String previewSize = "sm";
                String fullUrl = gifUrl(file, "md");
                if (fullUrl == null) fullUrl = gifUrl(file, "hd");
                if (previewUrl == null) {
                    previewUrl = fullUrl;
                    previewSize = gifUrl(file, "md") != null ? "md" : "hd";
                }
                if (fullUrl == null) fullUrl = previewUrl;
                if (previewUrl != null && fullUrl != null) {
                    JSONObject tier = file.optJSONObject(previewSize);
                    JSONObject g = tier != null ? tier.optJSONObject("gif") : null;
                    int w = g != null ? g.optInt("width", 0) : 0;
                    int h = g != null ? g.optInt("height", 0) : 0;
                    list.add(new GifResult(previewUrl, fullUrl, w, h));
                }
            }
        } catch (Exception e) {
            AppLogger.log("KlipyClient", "parse()", e);
        }
        return list;
    }

    private static String gifUrl(JSONObject file, String size) {
        return formatUrl(file, size, "gif");
    }

    private static String formatUrl(JSONObject file, String size, String format) {
        JSONObject tier = file.optJSONObject(size);
        if (tier == null) return null;
        JSONObject f = tier.optJSONObject(format);
        String url = f != null ? f.optString("url", "") : "";
        return url.isEmpty() ? null : url;
    }

    /** The first of these sizes that has the format, or null. */
    private static String firstUrl(JSONObject file, String format, String... sizes) {
        for (String size : sizes) {
            String url = formatUrl(file, size, format);
            if (url != null) return url;
        }
        return null;
    }

    // Stickers come in the same shape as GIFs, with transparent files.
    static List<StickerResult> parseStickers(String json) {
        List<StickerResult> list = new ArrayList<>();
        try {
            JSONObject root = new JSONObject(json);
            if (!root.optBoolean("result", false)) return list;
            JSONObject dataWrap = root.optJSONObject("data");
            JSONArray data = dataWrap != null ? dataWrap.optJSONArray("data") : null;
            if (data == null) return list;
            for (int i = 0; i < data.length(); i++) {
                JSONObject item = data.optJSONObject(i);
                JSONObject file = item != null ? item.optJSONObject("file") : null;
                if (file == null) continue;
                String gif = firstUrl(file, "gif", "md", "hd", "sm");
                String webp = firstUrl(file, "webp", "md", "hd", "sm");
                String png = firstUrl(file, "png", "md", "hd", "sm");
                String preview = firstUrl(file, "gif", "sm", "xs", "md", "hd");
                if (preview == null) preview = firstUrl(file, "webp", "sm", "xs", "md", "hd");
                if (preview == null) preview = png;
                if (preview != null && (gif != null || webp != null || png != null)) {
                    list.add(new StickerResult(preview, webp, png, gif));
                }
            }
        } catch (Exception e) {
            AppLogger.log("KlipyClient", "parseStickers()", e);
        }
        return list;
    }
}
