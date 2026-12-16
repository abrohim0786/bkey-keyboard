package com.bbgboard.keyboard;

import android.app.ActivityManager;
import android.content.Context;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import com.google.mediapipe.tasks.genai.llminference.LlmInference;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Tier-1B Zero-Key On-Device Open-Source LLM Engine ({@code full} flavor only), powered by
 * Google's MediaPipe {@link LlmInference} running open-source {@code .task} bundles stored in
 * {@code filesDir/bkey_ai/model.task}.
 *
 * Strictly guarded for 64-bit ARM/x86_64 devices with sufficient RAM, lazily initialized on a
 * single background executor, and automatically released on low memory / service destroy.
 */
final class BkeyLocalLlmHelper {

    static final class ModelPreset {
        final String id;
        final String label;
        final String summary;
        final String downloadUrl;
        final long approxBytes;

        ModelPreset(String id, String label, String summary, String downloadUrl, long approxBytes) {
            this.id = id;
            this.label = label;
            this.summary = summary;
            this.downloadUrl = downloadUrl;
            this.approxBytes = approxBytes;
        }
    }

    interface DownloadListener {
        void onProgress(int percent, long downloadedBytes, long totalBytes);
        void onCompleted(boolean success, String message);
    }

    private static final String MODEL_DIR = "bkey_ai";
    private static final String MODEL_FILE = "model.task";
    private static final String MODEL_TMP_FILE = "model.task.tmp";
    private static final long MIN_VALID_MODEL_BYTES = 1024L * 1024L; // 1 MB sanity threshold
    private static final long MIN_TOTAL_RAM_BYTES = 2_500_000_000L; // ~2.5 GB+ devices

    private static final ModelPreset[] PRESETS = new ModelPreset[]{
            new ModelPreset(
                    "qwen25_05b",
                    "Qwen2.5 0.5B Instruct (~521 MB)",
                    "Recommended • Multilingual (English, Hinglish, Benglish, Hindi, Bangla)",
                    "https://huggingface.co/litert-community/Qwen2.5-0.5B-Instruct/resolve/main/Qwen2.5-0.5B-Instruct_multi-prefill-seq_q8_ekv1280.task?download=true",
                    546_660_344L
            ),
            new ModelPreset(
                    "smollm_135m",
                    "SmolLM 135M Instruct (~159 MB)",
                    "Compact & fast • Lightweight choice for smaller storage",
                    "https://huggingface.co/litert-community/SmolLM-135M-Instruct/resolve/main/SmolLM-135M-Instruct_multi-prefill-seq_q8_ekv1280.task?download=true",
                    166_754_726L
            )
    };

    private static final Object MODEL_LOCK = new Object();
    private static volatile LlmInference cachedInference;
    private static volatile String cachedModelPath;

    private static final ExecutorService DOWNLOAD_EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "bkey-llm-download");
        t.setUncaughtExceptionHandler(AppLogger.BACKGROUND_HANDLER);
        t.setDaemon(true);
        return t;
    });

    private static final AtomicBoolean downloading = new AtomicBoolean(false);
    private static final AtomicBoolean cancelRequested = new AtomicBoolean(false);
    private static volatile int currentPercent = 0;
    private static volatile DownloadListener activeListener;
    private static volatile Handler mainHandler;

    private BkeyLocalLlmHelper() {}

    private static Handler mainHandler() {
        Handler h = mainHandler;
        if (h == null) {
            synchronized (BkeyLocalLlmHelper.class) {
                h = mainHandler;
                if (h == null) {
                    h = new Handler(Looper.getMainLooper());
                    mainHandler = h;
                }
            }
        }
        return h;
    }

    static ModelPreset[] getDownloadPresets() {
        return PRESETS;
    }

    static File getModelFile(Context context) {
        if (context == null) return null;
        File dir = new File(context.getApplicationContext().getFilesDir(), MODEL_DIR);
        return new File(dir, MODEL_FILE);
    }

    static boolean isDeviceSupported(Context context) {
        try {
            if (Build.SUPPORTED_64_BIT_ABIS == null || Build.SUPPORTED_64_BIT_ABIS.length == 0) {
                return false;
            }
            if (context != null) {
                ActivityManager am = (ActivityManager) context.getApplicationContext()
                        .getSystemService(Context.ACTIVITY_SERVICE);
                if (am != null) {
                    ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
                    am.getMemoryInfo(mi);
                    if (mi.totalMem > 0 && mi.totalMem < MIN_TOTAL_RAM_BYTES) {
                        return false;
                    }
                }
            }
            return true;
        } catch (Throwable t) {
            AppLogger.log("BkeyLocalLlmHelper", "isDeviceSupported", t);
            return false;
        }
    }

    static boolean hasReadyModel(Context context) {
        try {
            File f = getModelFile(context);
            return f != null && f.isFile() && f.length() >= MIN_VALID_MODEL_BYTES;
        } catch (Throwable ignored) {
            return false;
        }
    }

    static long getModelSizeBytes(Context context) {
        File f = getModelFile(context);
        return (f != null && f.isFile()) ? f.length() : 0L;
    }

    static boolean isDownloading() {
        return downloading.get();
    }

    static int getDownloadProgress() {
        return currentPercent;
    }

    static void setDownloadListener(DownloadListener listener) {
        activeListener = listener;
    }

    static void cancelDownload() {
        cancelRequested.set(true);
    }

    static void startDownload(Context context, ModelPreset preset) {
        if (context == null || preset == null) return;
        if (!downloading.compareAndSet(false, true)) return;

        final Context appCtx = context.getApplicationContext();
        cancelRequested.set(false);
        currentPercent = 0;

        DOWNLOAD_EXECUTOR.execute(() -> {
            HttpURLConnection conn = null;
            File dir = new File(appCtx.getFilesDir(), MODEL_DIR);
            File tmp = new File(dir, MODEL_TMP_FILE);
            File dest = new File(dir, MODEL_FILE);
            try {
                if (!dir.exists() && !dir.mkdirs()) {
                    notifyCompleted(false, "Could not create model directory");
                    return;
                }
                if (tmp.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    tmp.delete();
                }

                conn = openFollowingRedirects(preset.downloadUrl);
                int code = conn.getResponseCode();
                if (code < 200 || code >= 300) {
                    notifyCompleted(false, "Download failed (HTTP " + code + ")");
                    return;
                }

                long total = conn.getContentLengthLong();
                if (total <= 0) total = preset.approxBytes;
                long downloaded = 0L;
                int lastReportedPct = -1;

                try (InputStream in = new BufferedInputStream(conn.getInputStream(), 65536);
                     FileOutputStream out = new FileOutputStream(tmp, false)) {
                    byte[] buf = new byte[65536];
                    int n;
                    while ((n = in.read(buf)) != -1) {
                        if (cancelRequested.get()) {
                            //noinspection ResultOfMethodCallIgnored
                            tmp.delete();
                            notifyCompleted(false, "Download cancelled");
                            return;
                        }
                        out.write(buf, 0, n);
                        downloaded += n;
                        int pct = total > 0 ? (int) Math.min(99L, (downloaded * 100L) / total) : 0;
                        if (pct != lastReportedPct) {
                            lastReportedPct = pct;
                            currentPercent = pct;
                            notifyProgress(pct, downloaded, total);
                        }
                    }
                    out.flush();
                }

                if (downloaded < MIN_VALID_MODEL_BYTES) {
                    //noinspection ResultOfMethodCallIgnored
                    tmp.delete();
                    notifyCompleted(false, "Downloaded file is incomplete");
                    return;
                }

                releaseModel();
                if (dest.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    dest.delete();
                }
                if (!tmp.renameTo(dest)) {
                    //noinspection ResultOfMethodCallIgnored
                    tmp.delete();
                    notifyCompleted(false, "Failed to finalize model file");
                    return;
                }

                new KeyboardPreferences(appCtx).setLocalAiModelName(preset.label);
                currentPercent = 100;
                notifyProgress(100, downloaded, downloaded);
                notifyCompleted(true, preset.label);
            } catch (Throwable t) {
                AppLogger.log("BkeyLocalLlmHelper", "startDownload", t);
                if (tmp.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    tmp.delete();
                }
                notifyCompleted(false, "Download failed: check internet connection");
            } finally {
                if (conn != null) conn.disconnect();
                downloading.set(false);
                cancelRequested.set(false);
            }
        });
    }

    static void importModelFromUri(Context context, Uri uri, String displayName, DownloadListener callback) {
        if (context == null || uri == null) {
            if (callback != null) mainHandler().post(() -> callback.onCompleted(false, "No file selected"));
            return;
        }
        if (!downloading.compareAndSet(false, true)) {
            if (callback != null) mainHandler().post(() -> callback.onCompleted(false, "Busy with another operation"));
            return;
        }

        final Context appCtx = context.getApplicationContext();
        cancelRequested.set(false);
        currentPercent = 0;

        DOWNLOAD_EXECUTOR.execute(() -> {
            File dir = new File(appCtx.getFilesDir(), MODEL_DIR);
            File tmp = new File(dir, MODEL_TMP_FILE);
            File dest = new File(dir, MODEL_FILE);
            try {
                if (!dir.exists() && !dir.mkdirs()) {
                    postCallback(callback, false, "Could not create model directory");
                    return;
                }
                if (tmp.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    tmp.delete();
                }
                long copied = 0L;
                try (InputStream in = appCtx.getContentResolver().openInputStream(uri);
                     FileOutputStream out = new FileOutputStream(tmp, false)) {
                    if (in == null) {
                        postCallback(callback, false, "Cannot read selected file");
                        return;
                    }
                    byte[] buf = new byte[65536];
                    int n;
                    while ((n = in.read(buf)) != -1) {
                        out.write(buf, 0, n);
                        copied += n;
                    }
                    out.flush();
                }

                if (copied < MIN_VALID_MODEL_BYTES) {
                    //noinspection ResultOfMethodCallIgnored
                    tmp.delete();
                    postCallback(callback, false, "Selected file is too small to be a .task model");
                    return;
                }

                releaseModel();
                if (dest.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    dest.delete();
                }
                if (!tmp.renameTo(dest)) {
                    //noinspection ResultOfMethodCallIgnored
                    tmp.delete();
                    postCallback(callback, false, "Could not save imported model");
                    return;
                }

                String cleanName = (displayName != null && !displayName.trim().isEmpty())
                        ? displayName.trim() : "Imported .task model";
                new KeyboardPreferences(appCtx).setLocalAiModelName(cleanName);
                postCallback(callback, true, cleanName);
            } catch (Throwable t) {
                AppLogger.log("BkeyLocalLlmHelper", "importModelFromUri", t);
                if (tmp.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    tmp.delete();
                }
                postCallback(callback, false, "Import failed");
            } finally {
                downloading.set(false);
            }
        });
    }

    static boolean deleteModel(Context context) {
        if (context == null) return false;
        cancelRequested.set(true);
        releaseModel();
        boolean deleted = false;
        try {
            File dir = new File(context.getApplicationContext().getFilesDir(), MODEL_DIR);
            File model = new File(dir, MODEL_FILE);
            File tmp = new File(dir, MODEL_TMP_FILE);
            if (tmp.exists()) {
                //noinspection ResultOfMethodCallIgnored
                tmp.delete();
            }
            if (model.exists()) {
                deleted = model.delete();
            }
            new KeyboardPreferences(context.getApplicationContext()).setLocalAiModelName("");
        } catch (Throwable t) {
            AppLogger.log("BkeyLocalLlmHelper", "deleteModel", t);
        }
        return deleted;
    }

    static void releaseModel() {
        synchronized (MODEL_LOCK) {
            if (cachedInference != null) {
                try {
                    cachedInference.close();
                } catch (Throwable ignored) {}
                cachedInference = null;
                cachedModelPath = null;
            }
        }
    }

    /**
     * Synchronous inference call intended for {@link WritingToolsEngine}'s background executor.
     * Returns up to 3 clean variations or {@code null} on unsupported/unavailable/OOM devices.
     */
    static List<String> run(Context context, String text, int action) {
        if (context == null || text == null || text.trim().isEmpty()) return null;
        Context appCtx = context.getApplicationContext();
        if (!isDeviceSupported(appCtx) || !hasReadyModel(appCtx)) return null;

        File modelFile = getModelFile(appCtx);
        if (modelFile == null) return null;
        String path = modelFile.getAbsolutePath();

        synchronized (MODEL_LOCK) {
            try {
                if (cachedInference == null || !path.equals(cachedModelPath)) {
                    releaseModel();
                    LlmInference.LlmInferenceOptions options = LlmInference.LlmInferenceOptions.builder()
                            .setModelPath(path)
                            .setMaxTokens(512)
                            .setMaxTopK(40)
                            .build();
                    cachedInference = LlmInference.createFromOptions(appCtx, options);
                    cachedModelPath = path;
                }
                String prompt = buildPrompt(text.trim(), action);
                String raw = cachedInference.generateResponse(prompt);
                List<String> parsed = parseModelOutput(raw);
                return parsed.isEmpty() ? null : parsed;
            } catch (OutOfMemoryError oom) {
                AppLogger.log("BkeyLocalLlmHelper", "OutOfMemoryError during inference", oom);
                releaseModel();
                return null;
            } catch (Throwable t) {
                AppLogger.log("BkeyLocalLlmHelper", "run(action=" + action + ")", t);
                releaseModel();
                return null;
            }
        }
    }

    static String buildPrompt(String input, int action) {
        String task;
        switch (action) {
            case WritingToolsEngine.ACTION_PROOFREAD:
                task = "Proofread and fix grammar, spelling, and punctuation while keeping the user's language (English, Hinglish, Benglish, Hindi, or Bangla).";
                break;
            case WritingToolsEngine.ACTION_PROFESSIONAL:
                task = "Rewrite politely in a clear, professional tone (fixing broken grammar cleanly across English, Hinglish, Benglish, Hindi, or Bangla).";
                break;
            case WritingToolsEngine.ACTION_FRIENDLY:
                task = "Rewrite in a warm, natural, friendly tone while preserving language (English, Hinglish, Benglish, Hindi, or Bangla).";
                break;
            case WritingToolsEngine.ACTION_SHORTEN:
                task = "Shorten to be crisp and direct while preserving meaning and language (English, Hinglish, Benglish, Hindi, or Bangla).";
                break;
            case WritingToolsEngine.ACTION_ELABORATE:
                task = "Elaborate slightly with natural detail while staying concise and keeping the user's language (English, Hinglish, Benglish, Hindi, or Bangla).";
                break;
            case WritingToolsEngine.ACTION_EMOJIFY:
                task = "Keep the exact meaning and language (English, Hinglish, Benglish, Hindi, or Bangla) and add fitting emojis.";
                break;
            case WritingToolsEngine.ACTION_REPHRASE:
            default:
                task = "Rephrase smoothly and naturally while preserving meaning and language (English, Hinglish, Benglish, Hindi, or Bangla).";
                break;
        }
        return task + " Return only the rewritten text (optionally up to 2 alternatives separated by ---) with no quotes or explanation.\n\nText:\n" + input + "\n\nRewrite:\n";
    }

    static List<String> parseModelOutput(String raw) {
        List<String> out = new ArrayList<>();
        if (raw == null) return out;
        String cleaned = raw
                .replace("<|im_end|>", "")
                .replace("<|endoftext|>", "")
                .replace("<end_of_turn>", "")
                .replace("</s>", "")
                .trim();
        if (cleaned.isEmpty()) return out;

        // Remove common chatty lead-ins from small instruction models.
        cleaned = cleaned.replaceFirst("(?is)^(sure[,!.:]?\\s*(here('s| is| are)[^:\\n]*:)?\\s*)", "").trim();
        cleaned = cleaned.replaceFirst("(?is)^(rewritten(\\s+text)?\\s*:\\s*)", "").trim();

        String[] parts = cleaned.split("\\r?\\n\\s*(?:---|\\|\\|\\|)\\s*\\r?\\n|\\s*\\|\\|\\|\\s*");
        Set<String> seen = new LinkedHashSet<>();
        for (String p : parts) {
            String item = p.trim()
                    .replaceFirst("^(?:\\d+[.)]|[-*•])\\s+", "")
                    .replaceAll("^[\"`]+|[\"`]+$", "")
                    .trim();
            if (!item.isEmpty()) {
                seen.add(item);
                if (seen.size() >= 3) break;
            }
        }
        out.addAll(seen);
        return out;
    }

    private static HttpURLConnection openFollowingRedirects(String initialUrl) throws Exception {
        String current = initialUrl;
        for (int hops = 0; hops < 6; hops++) {
            HttpURLConnection conn = (HttpURLConnection) new URL(current).openConnection();
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(30000);
            conn.setRequestProperty("User-Agent", "bkey-keyboard/1.0");
            int code = conn.getResponseCode();
            if (code == HttpURLConnection.HTTP_MOVED_PERM
                    || code == HttpURLConnection.HTTP_MOVED_TEMP
                    || code == 307 || code == 308) {
                String loc = conn.getHeaderField("Location");
                conn.disconnect();
                if (loc == null || loc.isEmpty()) {
                    throw new java.io.IOException("Redirect missing Location");
                }
                current = new URL(new URL(current), loc).toString();
                continue;
            }
            return conn;
        }
        throw new java.io.IOException("Too many redirects");
    }

    private static void notifyProgress(int pct, long downloaded, long total) {
        DownloadListener l = activeListener;
        if (l != null) {
            mainHandler().post(() -> {
                DownloadListener cur = activeListener;
                if (cur != null) cur.onProgress(pct, downloaded, total);
            });
        }
    }

    private static void notifyCompleted(boolean success, String message) {
        DownloadListener l = activeListener;
        if (l != null) {
            mainHandler().post(() -> {
                DownloadListener cur = activeListener;
                if (cur != null) cur.onCompleted(success, message);
            });
        }
    }

    private static void postCallback(DownloadListener cb, boolean success, String msg) {
        if (cb != null) {
            mainHandler().post(() -> cb.onCompleted(success, msg));
        }
    }
}
