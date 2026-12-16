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

/**
 * Fetches animated GIFs with zero user API key required.
 *
 * 1. Primary (when {@link BuildConfig#KLIPY_API_KEY} is embedded by CI): uses KLIPY seamlessly.
 * 2. Automatic 100% free no-key fallback (when built without a KLIPY secret or if KLIPY fails):
 *    queries Wikimedia Commons' public MediaWiki API with zero API key and zero cost.
 */
final class KlipyClient {

    private KlipyClient() {}

    static final String[] TRENDING_QUERIES = {
            "cat funny", "thumbs up", "dance", "applause", "heart"
    };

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
        GifResult(String previewUrl, String fullUrl) {
            this.previewUrl = previewUrl;
            this.fullUrl = fullUrl;
        }
    }

    interface Callback {
        void onResult(List<GifResult> results, String error);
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

    static void trending(Callback cb) {
        EXECUTOR.execute(() -> {
            String key = resolveBuiltInKey();
            if (!key.isEmpty()) {
                HttpResult klipyRes = httpGet(buildTrendingUrl(key));
                if (klipyRes.body != null) {
                    List<GifResult> parsed = parseKlipy(klipyRes.body);
                    if (!parsed.isEmpty()) {
                        lastProviderKlipy = true;
                        postSuccess(cb, parsed);
                        return;
                    }
                }
            }
            fetchWikimediaTrending(cb);
        });
    }

    static void search(String query, Callback cb) {
        final String cleanQuery = query == null ? "" : query.trim();
        if (cleanQuery.isEmpty()) {
            trending(cb);
            return;
        }
        EXECUTOR.execute(() -> {
            String key = resolveBuiltInKey();
            if (!key.isEmpty()) {
                HttpResult klipyRes = httpGet(buildSearchUrl(key, cleanQuery));
                if (klipyRes.body != null) {
                    List<GifResult> parsed = parseKlipy(klipyRes.body);
                    if (!parsed.isEmpty()) {
                        lastProviderKlipy = true;
                        postSuccess(cb, parsed);
                        return;
                    }
                }
            }
            fetchWikimediaSearch(cleanQuery, cb);
        });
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

    private static String enc(String s) {
        try {
            return URLEncoder.encode(s == null ? "" : s, "UTF-8");
        } catch (Exception e) {
            return "";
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

    // KLIPY's response shape: {"result":true,"data":{"data":[{"id":..,"file":{
    //   "xs":{"gif":{"url":..}}, "sm":{...}, "md":{...}, "hd":{...}
    // }}, ...]}}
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
                String fullUrl = gifUrl(file, "md");
                if (fullUrl == null) fullUrl = gifUrl(file, "hd");
                if (previewUrl == null) previewUrl = fullUrl;
                if (fullUrl == null) fullUrl = previewUrl;
                if (previewUrl != null && fullUrl != null) {
                    list.add(new GifResult(previewUrl, fullUrl));
                }
            }
        } catch (Exception e) {
            AppLogger.log("KlipyClient", "parseKlipy()", e);
        }
        return list;
    }

    // Wikimedia Commons MediaWiki API response shape:
    // {"query":{"pages":{"123":{"imageinfo":[{"url":"...","thumburl":"...","mime":"image/gif"}]}}}}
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
        JSONObject tier = file.optJSONObject(size);
        if (tier == null) return null;
        JSONObject gif = tier.optJSONObject("gif");
        return gif != null ? gif.optString("url", null) : null;
    }
}
