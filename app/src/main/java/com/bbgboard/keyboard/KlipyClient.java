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
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.BooleanSupplier;

/**
 * Fetches animated GIFs (with automatic zero-key Wikimedia Commons fallback) and KLIPY stickers.
 *
 * 1. Primary (when {@link BuildConfig#KLIPY_API_KEY} is embedded by CI): uses KLIPY seamlessly.
 * 2. Automatic 100% free no-key fallback for GIFs (when built without a KLIPY secret or if KLIPY fails):
 *    queries Wikimedia Commons' public MediaWiki API with zero API key and zero cost.
 */
final class KlipyClient {
    private KlipyClient() {}

    static final String[] TRENDING_QUERIES = {
            "cat funny", "thumbs up", "dance", "applause", "heart"
    };
    static final String RATING = "g";
    /** KLIPY's most items in one page; further items come page by page (page starts at 1). */
    static final int PER_PAGE = 50;

    private static volatile boolean lastProviderKlipy = hasBuiltInKey();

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
        final int width;
        final int height;
        GifResult(String previewUrl, String fullUrl) {
            this(previewUrl, fullUrl, 0, 0);
        }
        GifResult(String previewUrl, String fullUrl, int width, int height) {
            this.previewUrl = previewUrl;
            this.fullUrl = fullUrl;
            this.width = width;
            this.height = height;
        }
    }

    /** The first few GIFs for words still being typed; skipped when they have changed by its turn. */
    static void searchFew(String query, int count, BooleanSupplier wanted, Callback cb) {
        String key = resolveBuiltInKey();
        if (key.isEmpty()) {
            mainHandler().post(() -> cb.onResult(new ArrayList<>(), null));
            return;
        }
        fetchJson("https://api.klipy.com/api/v1/" + enc(key)
                + "/gifs/search?per_page=" + count + "&page=1&rating=" + RATING + "&q=" + enc(query),
                KlipyClient::parseKlipy, wanted, cb::onResult);
    }

    /** The same for stickers. */
    static void searchFewStickers(String query, int count, BooleanSupplier wanted, StickerCallback cb) {
        String key = resolveBuiltInKey();
        if (key.isEmpty()) {
            mainHandler().post(() -> cb.onResult(new ArrayList<>(), null));
            return;
        }
        fetchJson(klipyStickersUrl(key, "search?per_page=" + count + "&page=1&rating=" + RATING + "&q=" + enc(query)),
                KlipyClient::parseStickers, wanted, cb::onResult);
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

    interface Callback {
        void onResult(List<GifResult> results, String error);
    }

    interface StickerCallback {
        void onResult(List<StickerResult> results, String error);
    }

    static boolean hasBuiltInKey() {
        String key = BuildConfig.KLIPY_API_KEY;
        return key != null && !key.trim().isEmpty();
    }

    static boolean isUsingKlipy() {
        return lastProviderKlipy;
    }

    static String resolveBuiltInKey() {
        String key = BuildConfig.KLIPY_API_KEY;
        return key == null ? "" : key.trim();
    }

    static String buildTrendingUrl(String apiKey) {
        return "https://api.klipy.com/api/v1/" + enc(apiKey) + "/gifs/trending?per_page=60";
    }

    static String buildSearchUrl(String apiKey, String query) {
        return "https://api.klipy.com/api/v1/" + enc(apiKey) + "/gifs/search?per_page=60&q=" + enc(query);
    }

    static String buildWikimediaSearchUrl(String query) {
        String q = query == null ? "" : query.trim();
        String encoded = enc(q);
        String gsr = encoded.isEmpty()
                ? "filetype:bitmap+filemime:image/gif"
                : "filetype:bitmap+filemime:image/gif+" + encoded;
        return "https://commons.wikimedia.org/w/api.php?action=query&generator=search&gsrnamespace=6&gsrsearch="
                + gsr + "&gsrlimit=24&prop=imageinfo&iiprop=url|mime|thumburl&iiurlwidth=240&format=json";
    }

    private static String klipyStickersUrl(String apiKey, String path) {
        return "https://api.klipy.com/api/v1/" + enc(apiKey) + "/stickers/" + path;
    }

    static void trending(Callback cb) {
        trending(1, cb);
    }

    static void trending(int page, Callback cb) {
        EXECUTOR.execute(() -> {
            String key = resolveBuiltInKey();
            if (!key.isEmpty()) {
                String url = "https://api.klipy.com/api/v1/" + enc(key)
                        + "/gifs/trending?per_page=" + PER_PAGE + "&page=" + page + "&rating=" + RATING;
                HttpResult klipyRes = httpGet(url);
                if (klipyRes.body != null) {
                    List<GifResult> parsed = parseKlipy(klipyRes.body);
                    if (!parsed.isEmpty()) {
                        lastProviderKlipy = true;
                        postSuccess(cb, parsed);
                        return;
                    }
                }
            }
            if (page > 1) {
                postSuccess(cb, new ArrayList<>());
            } else {
                fetchWikimediaTrending(cb);
            }
        });
    }

    static void search(String query, Callback cb) {
        search(query, 1, cb);
    }

    static void search(String query, int page, Callback cb) {
        final String cleanQuery = query == null ? "" : query.trim();
        if (cleanQuery.isEmpty()) {
            trending(page, cb);
            return;
        }
        EXECUTOR.execute(() -> {
            String key = resolveBuiltInKey();
            if (!key.isEmpty()) {
                String url = "https://api.klipy.com/api/v1/" + enc(key)
                        + "/gifs/search?per_page=" + PER_PAGE + "&page=" + page + "&rating=" + RATING + "&q=" + enc(cleanQuery);
                HttpResult klipyRes = httpGet(url);
                if (klipyRes.body != null) {
                    List<GifResult> parsed = parseKlipy(klipyRes.body);
                    if (!parsed.isEmpty()) {
                        lastProviderKlipy = true;
                        postSuccess(cb, parsed);
                        return;
                    }
                }
            }
            if (page > 1) {
                postSuccess(cb, new ArrayList<>());
            } else {
                fetchWikimediaSearch(cleanQuery, cb);
            }
        });
    }

    static void trendingStickers(int page, StickerCallback cb) {
        String key = resolveBuiltInKey();
        if (key.isEmpty()) {
            mainHandler().post(() -> cb.onResult(new ArrayList<>(), null));
            return;
        }
        fetchJson(klipyStickersUrl(key, "trending?per_page=" + PER_PAGE + "&page=" + page + "&rating=" + RATING),
                KlipyClient::parseStickers, cb::onResult);
    }

    static void searchStickers(String query, int page, StickerCallback cb) {
        String key = resolveBuiltInKey();
        if (key.isEmpty()) {
            mainHandler().post(() -> cb.onResult(new ArrayList<>(), null));
            return;
        }
        fetchJson(klipyStickersUrl(key, "search?per_page=" + PER_PAGE + "&page=" + page + "&rating=" + RATING + "&q=" + enc(query)),
                KlipyClient::parseStickers, cb::onResult);
    }

    private static void fetchWikimediaTrending(Callback cb) {
        List<GifResult> combined = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        String lastError = null;
        boolean anyOk = false;
        int startIdx = (int) (Math.abs(System.currentTimeMillis() / 60000L) % TRENDING_QUERIES.length);

        for (int offset = 0; offset < TRENDING_QUERIES.length; offset++) {
            String keyword = TRENDING_QUERIES[(startIdx + offset) % TRENDING_QUERIES.length];
            HttpResult res = httpGet(buildWikimediaSearchUrl(keyword));
            if (res.body != null) {
                anyOk = true;
                List<GifResult> batch = parseWikimedia(res.body);
                for (GifResult g : batch) {
                    if (seen.add(g.fullUrl)) {
                        combined.add(g);
                        if (combined.size() >= 24) break;
                    }
                }
            } else if (res.error != null) {
                lastError = res.error;
            }
            if (combined.size() >= 16 && offset >= 1) {
                break;
            }
        }

        if (!combined.isEmpty() || anyOk) {
            lastProviderKlipy = false;
            postSuccess(cb, combined);
        } else {
            postError(cb, lastError != null ? lastError : "network error");
        }
    }

    private static void fetchWikimediaSearch(String query, Callback cb) {
        HttpResult res = httpGet(buildWikimediaSearchUrl(query));
        if (res.body != null) {
            lastProviderKlipy = false;
            postSuccess(cb, parseWikimedia(res.body));
        } else {
            postError(cb, res.error != null ? res.error : "network error");
        }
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
            HttpResult res = httpGet(urlStr);
            if (res.body == null) {
                postError(cb, res.error != null ? res.error : "network error");
                return;
            }
            List<T> out = parser.parse(res.body);
            mainHandler().post(() -> cb.onResult(out, null));
        });
    }

    private static String enc(String s) {
        try {
            return URLEncoder.encode(s == null ? "" : s, "UTF-8");
        } catch (Exception e) {
            return s == null ? "" : s;
        }
    }

    private static final class HttpResult {
        final String body;
        final String error;
        HttpResult(String body, String error) {
            this.body = body;
            this.error = error;
        }
    }

    private static HttpResult httpGet(String urlStr) {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(urlStr).openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(10000);
            conn.setRequestProperty("User-Agent", "BKeyKeyboard/1.0");
            int code = conn.getResponseCode();
            InputStream in = code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream();
            StringBuilder sb = new StringBuilder();
            if (in != null) {
                try (BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = r.readLine()) != null) sb.append(line);
                }
            }
            if (code < 200 || code >= 300) {
                return new HttpResult(null, "HTTP " + code);
            }
            return new HttpResult(sb.toString(), null);
        } catch (Exception e) {
            return new HttpResult(null, e.getMessage() == null ? "network error" : e.getMessage());
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static void postSuccess(Callback cb, List<GifResult> out) {
        mainHandler().post(() -> cb.onResult(out, null));
    }

    private static void postError(Callback cb, String msg) {
        mainHandler().post(() -> cb.onResult(new ArrayList<>(), msg));
    }

    private static <T> void postError(Done<T> cb, String msg) {
        mainHandler().post(() -> cb.onResult(new ArrayList<>(), msg));
    }

    static List<GifResult> parseKlipy(String json) {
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
            AppLogger.log("KlipyClient", "parseKlipy()", e);
        }
        return list;
    }

    static List<GifResult> parseWikimedia(String json) {
        List<GifResult> list = new ArrayList<>();
        try {
            JSONObject root = new JSONObject(json);
            JSONObject query = root.optJSONObject("query");
            JSONObject pages = query != null ? query.optJSONObject("pages") : null;
            if (pages == null) return list;
            Iterator<String> keys = pages.keys();
            while (keys.hasNext()) {
                String k = keys.next();
                JSONObject page = pages.optJSONObject(k);
                if (page == null) continue;
                JSONArray infos = page.optJSONArray("imageinfo");
                if (infos == null || infos.length() == 0) continue;
                JSONObject info = infos.optJSONObject(0);
                if (info == null) continue;
                String fullUrl = info.optString("url", "");
                if (fullUrl.isEmpty()) continue;
                String mime = info.optString("mime", "");
                if (!mime.isEmpty() && !"image/gif".equalsIgnoreCase(mime)
                        && !fullUrl.toLowerCase(Locale.ROOT).endsWith(".gif")) {
                    continue;
                }
                String previewUrl = info.optString("thumburl", "");
                if (previewUrl.isEmpty()) previewUrl = fullUrl;
                list.add(new GifResult(previewUrl, fullUrl));
            }
        } catch (Exception e) {
            AppLogger.log("KlipyClient", "parseWikimedia()", e);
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
