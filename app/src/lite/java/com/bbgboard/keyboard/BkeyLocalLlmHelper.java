package com.bbgboard.keyboard;

import android.content.Context;
import android.net.Uri;

import java.io.File;
import java.util.List;

/**
 * No-op stub for {@code lite} and {@code play} flavors (zero MediaPipe or network dependencies).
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

    private static final ModelPreset[] EMPTY_PRESETS = new ModelPreset[0];

    private BkeyLocalLlmHelper() {}

    static ModelPreset[] getDownloadPresets() {
        return EMPTY_PRESETS;
    }

    static File getModelFile(Context context) {
        return null;
    }

    static boolean isDeviceSupported(Context context) {
        return false;
    }

    static boolean hasReadyModel(Context context) {
        return false;
    }

    static long getModelSizeBytes(Context context) {
        return 0L;
    }

    static boolean isDownloading() {
        return false;
    }

    static int getDownloadProgress() {
        return 0;
    }

    static void setDownloadListener(DownloadListener listener) {}

    static void startDownload(Context context, ModelPreset preset) {}

    static void cancelDownload() {}

    static void importModelFromUri(Context context, Uri uri, String displayName, DownloadListener callback) {}

    static boolean deleteModel(Context context) {
        return false;
    }

    static void releaseModel() {}

    static List<String> run(Context context, String text, int action) {
        return null;
    }
}
