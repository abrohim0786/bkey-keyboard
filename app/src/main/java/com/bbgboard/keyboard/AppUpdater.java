package com.bbgboard.keyboard;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.content.pm.SigningInfo;
import android.os.Build;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import androidx.core.content.FileProvider;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

final class AppUpdater {
    private AppUpdater() {}

    private static final String VERSION_URL_LITE =
            "https://github.com/abrohim0786/bkey-keyboard/raw/main/release/bkey-latest.version";
    private static final String VERSION_URL_FULL =
            "https://github.com/abrohim0786/bkey-keyboard/raw/main/release/bkey-full-latest.version";
    private static final String UPDATE_FILE_NAME = "bkey-update.apk";
    private static final long MAX_APK_BYTES = 80L * 1024 * 1024;
    private static final java.util.concurrent.atomic.AtomicBoolean DOWNLOAD_IN_PROGRESS =
            new java.util.concurrent.atomic.AtomicBoolean(false);

    interface Callback {
        void onFinished(boolean success);
    }

    interface VersionCheckCallback {
        /** remoteVersionCode is null if the check itself failed (e.g. no network). */
        void onChecked(Integer remoteVersionCode);
    }

    /** Reads the tiny .version file published alongside the APK matching the currently installed flavor. */
    static void fetchRemoteVersionCode(final VersionCheckCallback cb) {
        final String versionUrl = BuildConfig.OTP_FEATURES_ENABLED ? VERSION_URL_FULL : VERSION_URL_LITE;
        Thread t = new Thread(() -> {
            Integer result = null;
            HttpURLConnection conn = null;
            try {
                conn = (HttpURLConnection) new URL(versionUrl).openConnection();
                conn.setConnectTimeout(8000);
                conn.setReadTimeout(8000);
                try (BufferedReader reader = new BufferedReader(
                        new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                    String line = reader.readLine();
                    if (line != null) {
                        result = Integer.parseInt(line.trim());
                    }
                }
            } catch (Exception e) {
                AppLogger.log("AppUpdater", "fetchRemoteVersionCode()", e);
            } finally {
                if (conn != null) conn.disconnect();
            }
            final Integer finalResult = result;
            new Handler(Looper.getMainLooper()).post(() -> cb.onChecked(finalResult));
        }, "bkey-update-check");
        t.setUncaughtExceptionHandler(AppLogger.BACKGROUND_HANDLER);
        t.start();
    }

    /**
     * Always fetches whichever build (lite or full) is currently installed on this device,
     * so a routine "check for updates" tap can never silently switch flavor and drop the
     * OTP feature/permissions — only the dedicated OTP-activation button does that on purpose.
     */
    static void downloadAndInstall(final Context appContext, final Callback cb) {
        downloadAndInstall(appContext, BuildConfig.OTP_FEATURES_ENABLED, cb);
    }

    // Downloads the APK ourselves on a plain background thread instead of handing it to
    // DownloadManager. DownloadManager's own ACTION_DOWNLOAD_COMPLETE broadcast used to be
    // the trigger for opening the installer automatically, but Android 10+ silently blocks
    // starting an activity from inside a BroadcastReceiver once the app isn't guaranteed to
    // be in the foreground at the exact moment the broadcast arrives -- no crash, no log,
    // the installer just never opens, which is exactly why it only ever worked after
    // manually tapping the "download finished" system notification. Downloading in-process
    // and calling tryInstall() straight from the main-thread completion callback, while the
    // settings screen that started this is still the one open on screen, opens the
    // installer every time with nothing left to tap.
    static void downloadAndInstall(final Context appContext, final boolean fetchFullBuild, final Callback cb) {
        final String versionUrl = fetchFullBuild ? VERSION_URL_FULL : VERSION_URL_LITE;
        final Handler mainHandler = new Handler(Looper.getMainLooper());
        if (!DOWNLOAD_IN_PROGRESS.compareAndSet(false, true)) {
            if (cb != null) mainHandler.post(() -> cb.onFinished(false));
            return;
        }
        Thread t = new Thread(() -> {
            boolean success = false;
            try {
                File extDir = appContext.getExternalFilesDir(null);
                if (extDir == null) throw new IOException("no external files dir");
                File dest = new File(extDir, UPDATE_FILE_NAME);

                // Prefer the GitHub Release asset: unlike the raw repo file, downloading the
                // Release asset is what GitHub's per-asset download counter counts, so in-app
                // updates show up in the Releases download numbers. The raw file stays as a
                // fallback for the short window where the version file is already updated but
                // the Release itself isn't published yet (or any other failure).
                String releaseUrl = null;
                try {
                    int code = readVersionCodeBlocking(versionUrl);
                    if (code > 0) {
                        releaseUrl = RELEASE_DOWNLOAD_BASE + (fetchFullBuild ? "bkey-plus-v" : "bkey-v") + code + ".apk";
                    }
                } catch (Exception e) {
                    AppLogger.log("AppUpdater", "downloadAndInstall() version lookup", e);
                }
                if (releaseUrl != null) {
                    success = downloadToFile(releaseUrl, dest);
                }
            } catch (Exception e) {
                AppLogger.log("AppUpdater", "downloadAndInstall()", e);
                success = false;
            } finally {
                DOWNLOAD_IN_PROGRESS.set(false);
            }

            final boolean finalSuccess = success;
            mainHandler.post(() -> {
                if (finalSuccess) {
                    File dest = new File(appContext.getExternalFilesDir(null), UPDATE_FILE_NAME);
                    boolean installed = tryInstall(appContext, dest);
                    if (cb != null) cb.onFinished(installed);
                } else {
                    if (cb != null) cb.onFinished(false);
                }
            });
        }, "bkey-update-download");
        t.setUncaughtExceptionHandler(AppLogger.BACKGROUND_HANDLER);
        t.start();
    }

    // ---- Pre-releases (Plus only, when the user turns on "Include pre-releases") ----

    private static final String RELEASES_API =
            "https://api.github.com/repos/abrohim0786/bkey-keyboard/releases?per_page=20";
    private static final java.util.regex.Pattern RELEASE_TAG =
            java.util.regex.Pattern.compile("^v(\\d+)\\.0(?:-beta(\\d+))?$");

    /** Order of builds: every beta of a version comes before that version's final build. */
    static long versionKey(int versionCode, int betaNumber) {
        return versionCode * 100L + (betaNumber > 0 ? betaNumber : 99);
    }

    static long installedKey() {
        return versionKey(BuildConfig.VERSION_CODE, BuildConfig.BETA_NUMBER);
    }

    /** The order key of a release tag ("v336.0", "v336.0-beta2"), or -1 for any other tag. */
    static long keyFromTag(String tag) {
        if (tag == null) return -1;
        java.util.regex.Matcher m = RELEASE_TAG.matcher(tag.trim());
        if (!m.matches()) return -1;
        try {
            int code = Integer.parseInt(m.group(1));
            int beta = m.group(2) == null ? 0 : Integer.parseInt(m.group(2));
            if (m.group(2) != null && (beta < 1 || beta > 98)) return -1;
            return versionKey(code, beta);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /** The APK file name a release carries for this build ("bkey-plus-v336-beta2.apk"), or null. */
    static String assetNameFor(String tag, boolean full) {
        if (keyFromTag(tag) < 0) return null;
        java.util.regex.Matcher m = RELEASE_TAG.matcher(tag.trim());
        if (!m.matches()) return null;
        return (full ? "bkey-plus-v" : "bkey-v") + m.group(1) + (m.group(2) == null ? "" : "-beta" + m.group(2)) + ".apk";
    }

    static final class Release {
        final long key;
        final String url;

        Release(long key, String url) {
            this.key = key;
            this.url = url;
        }
    }

    interface ReleaseCallback {
        /** release is null when the check failed (no network, GitHub not answering). */
        void onChecked(Release release);
    }

    /** The newest release (final or pre-release) that has this build's APK. */
    static void fetchNewestRelease(final boolean full, final ReleaseCallback cb) {
        Thread t = new Thread(() -> {
            Release best = null;
            HttpURLConnection conn = null;
            try {
                conn = (HttpURLConnection) new URL(RELEASES_API).openConnection();
                conn.setConnectTimeout(8000);
                conn.setReadTimeout(8000);
                conn.setRequestProperty("Accept", "application/vnd.github+json");
                if (conn.getResponseCode() == HttpURLConnection.HTTP_OK) {
                    StringBuilder sb = new StringBuilder();
                    try (BufferedReader reader = new BufferedReader(
                            new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                        String line;
                        while ((line = reader.readLine()) != null) sb.append(line);
                    }
                    org.json.JSONArray arr = new org.json.JSONArray(sb.toString());
                    for (int i = 0; i < arr.length(); i++) {
                        org.json.JSONObject rel = arr.getJSONObject(i);
                        if (rel.optBoolean("draft", false)) continue;
                        String tag = rel.optString("tag_name", "");
                        long key = keyFromTag(tag);
                        String want = assetNameFor(tag, full);
                        if (key < 0 || want == null || (best != null && key <= best.key)) continue;
                        org.json.JSONArray assets = rel.optJSONArray("assets");
                        if (assets == null) continue;
                        for (int j = 0; j < assets.length(); j++) {
                            org.json.JSONObject a = assets.getJSONObject(j);
                            String url = a.optString("browser_download_url", "");
                            if (want.equals(a.optString("name", "")) && url.startsWith("https://github.com/") && url.contains("/releases/download/")) {
                                best = new Release(key, url);
                                break;
                            }
                        }
                    }
                }
            } catch (Exception e) {
                AppLogger.log("AppUpdater", "fetchNewestRelease()", e);
                best = null;
            } finally {
                if (conn != null) conn.disconnect();
            }
            final Release result = best;
            new Handler(Looper.getMainLooper()).post(() -> cb.onChecked(result));
        }, "bkey-update-releases");
        t.setUncaughtExceptionHandler(AppLogger.BACKGROUND_HANDLER);
        t.start();
    }

    /** Downloads one release APK and opens the installer (same checks as a normal update). */
    static void downloadAndInstallUrl(final Context appContext, final String url, final Callback cb) {
        final Handler mainHandler = new Handler(Looper.getMainLooper());
        if (!DOWNLOAD_IN_PROGRESS.compareAndSet(false, true)) {
            if (cb != null) mainHandler.post(() -> cb.onFinished(false));
            return;
        }
        Thread t = new Thread(() -> {
            boolean success = false;
            try {
                File extDir = appContext.getExternalFilesDir(null);
                if (extDir == null) throw new IOException("no external files dir");
                success = downloadToFile(url, new File(extDir, UPDATE_FILE_NAME));
            } catch (Exception e) {
                AppLogger.log("AppUpdater", "downloadAndInstallUrl()", e);
            } finally {
                DOWNLOAD_IN_PROGRESS.set(false);
            }
            final boolean finalSuccess = success;
            mainHandler.post(() -> {
                boolean installed = finalSuccess
                        && tryInstall(appContext, new File(appContext.getExternalFilesDir(null), UPDATE_FILE_NAME));
                if (cb != null) cb.onFinished(installed);
            });
        }, "bkey-update-url");
        t.setUncaughtExceptionHandler(AppLogger.BACKGROUND_HANDLER);
        t.start();
    }

    private static final String RELEASE_DOWNLOAD_BASE =
            "https://github.com/abrohim0786/bkey-keyboard/releases/latest/download/";

    private static int readVersionCodeBlocking(String versionUrl) throws IOException {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(versionUrl).openConnection();
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(8000);
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                String line = reader.readLine();
                return line == null ? -1 : Integer.parseInt(line.trim());
            }
        } catch (NumberFormatException e) {
            return -1;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    /** Downloads url into dest atomically via a temp file. Returns true only on HTTP 200 with a valid-sized file. */
    private static boolean downloadToFile(String url, File dest) {
        HttpURLConnection conn = null;
        File tmp = new File(dest.getParentFile(), dest.getName() + ".tmp");
        try {
            if (tmp.exists()) tmp.delete();
            conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(30000);
            conn.setInstanceFollowRedirects(true);
            if (conn.getResponseCode() != HttpURLConnection.HTTP_OK) return false;
            long total = 0;
            try (InputStream in = conn.getInputStream();
                 OutputStream out = new FileOutputStream(tmp)) {
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) != -1) {
                    total += n;
                    if (total > MAX_APK_BYTES) {
                        out.flush();
                        tmp.delete();
                        return false;
                    }
                    out.write(buf, 0, n);
                }
            }
            if (total <= 0) {
                tmp.delete();
                return false;
            }
            if (dest.exists()) dest.delete();
            if (!tmp.renameTo(dest)) {
                tmp.delete();
                return false;
            }
            return true;
        } catch (Exception e) {
            AppLogger.log("AppUpdater", "downloadToFile()", e);
            if (tmp.exists()) tmp.delete();
            return false;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    /**
     * True only if the downloaded file is this same app (same package) signed with the same
     * certificate as the installed one. Android already refuses to update across different
     * signatures; checking first means a wrong file is deleted instead of being offered.
     */
    private static boolean isSameAppAndSigner(Context context, File apkFile) {
        try {
            PackageManager pm = context.getPackageManager();
            int flags = Build.VERSION.SDK_INT >= 28
                    ? PackageManager.GET_SIGNING_CERTIFICATES : PackageManager.GET_SIGNATURES;
            PackageInfo archive = pm.getPackageArchiveInfo(apkFile.getAbsolutePath(), flags);
            PackageInfo installed = pm.getPackageInfo(context.getPackageName(), flags);
            if (archive == null || installed == null) return false;
            if (!context.getPackageName().equals(archive.packageName)) return false;
            Signature[] a = signaturesOf(archive);
            Signature[] b = signaturesOf(installed);
            if (a == null || b == null || a.length == 0 || b.length == 0) return false;
            for (Signature x : a) {
                boolean found = false;
                for (Signature y : b) {
                    if (x.equals(y)) { found = true; break; }
                }
                if (!found) return false;
            }
            return true;
        } catch (Exception e) {
            AppLogger.log("AppUpdater", "isSameAppAndSigner()", e);
            return false;
        }
    }

    private static Signature[] signaturesOf(PackageInfo info) {
        if (Build.VERSION.SDK_INT >= 28) {
            SigningInfo si = info.signingInfo;
            if (si == null) return null;
            return si.hasMultipleSigners() ? si.getApkContentsSigners() : si.getSigningCertificateHistory();
        }
        return info.signatures;
    }

    private static boolean tryInstall(Context context, File apkFile) {
        if (!isSameAppAndSigner(context, apkFile)) {
            AppLogger.log("AppUpdater", "tryInstall() downloaded file is not a bkey build signed by us", null);
            if (apkFile.exists()) apkFile.delete();
            return false;
        }
        try {
            Uri apkUri = FileProvider.getUriForFile(context, context.getPackageName() + ".fileprovider", apkFile);
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(apkUri, "application/vnd.android.package-archive");
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_GRANT_READ_URI_PERMISSION);
            context.startActivity(intent);
            return true;
        } catch (Exception e) {
            AppLogger.log("AppUpdater", "tryInstall()", e);
            return false;
        }
    }
}
