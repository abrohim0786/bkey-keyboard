package com.bbgboard.keyboard;

import android.content.Context;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * Not a GIF cache/library in the GIF-provider sense — this only exists because Android's
 * commitContent()/ClipData APIs need an actual content:// file to hand to the receiving
 * app (WhatsApp, SMS, etc.), and that app may read it a short while after the user acts.
 * Every call here re-downloads a fresh copy under a unique name (no reuse of a previous
 * download for the same GIF, ever), and anything older than a short grace window is swept
 * away automatically — so nothing here is kept or reused as a stored library of the GIF provider media.
 */
final class GifDownloadCache {
    private GifDownloadCache() {}

    // Long enough for the receiving app to read a just-sent/just-copied GIF (including a
    // clipboard paste the user does a little while later), short enough that this never
    // becomes a standing collection of GIF files.
    private static final long MAX_AGE_MS = 10L * 60 * 1000;
    private static final long MAX_TOTAL_BYTES = 12L * 1024 * 1024;

    static File dir(Context c) {
        File d = new File(c.getCacheDir(), "gif_send");
        if (!d.exists()) d.mkdirs();
        sweepStale(d);
        return d;
    }

    static String downloadBlocking(Context c, String url) {
        return downloadBlocking(c, url, ".gif");
    }

    /** As above, saved with this extension (".gif", ".webp" or ".png") so it is served as that type. */
    static String downloadBlocking(Context c, String url, String ext) {
        HttpURLConnection conn = null;
        File dest = null;
        try {
            File cacheDir = dir(c);
            // Unique name every time — never reused/served from a prior download of the
            // same URL, so nothing here is treated as a cached/stored copy of the GIF provider media.
            String name = "g" + System.nanoTime() + ext;
            dest = new File(cacheDir, name);
            conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(15000);
            long total = 0;
            try (InputStream in = conn.getInputStream();
                 FileOutputStream out = new FileOutputStream(dest)) {
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) != -1) {
                    total += n;
                    if (total > MAX_TOTAL_BYTES) {
                        out.flush();
                        dest.delete();
                        return null;
                    }
                    out.write(buf, 0, n);
                }
            }
            if (total == 0) {
                dest.delete();
                return null;
            }
            sweepStale(cacheDir);
            return name;
        } catch (Exception e) {
            if (dest != null && dest.exists()) dest.delete();
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static void sweepStale(File dir) {
        try {
            File[] files = dir.listFiles();
            if (files == null) return;
            long now = System.currentTimeMillis();
            long total = 0;
            java.util.List<File> kept = new java.util.ArrayList<>();
            for (File f : files) {
                if (now - f.lastModified() > MAX_AGE_MS) {
                    f.delete();
                } else {
                    kept.add(f);
                    total += f.length();
                }
            }
            // Size cap on top of the age limit: drop the oldest first.
            if (total > MAX_TOTAL_BYTES) {
                java.util.Collections.sort(kept, (a, b) -> Long.compare(a.lastModified(), b.lastModified()));
                for (File f : kept) {
                    if (total <= MAX_TOTAL_BYTES) break;
                    total -= f.length();
                    f.delete();
                }
            }
        } catch (Exception e) {
            AppLogger.log("GifDownloadCache", "sweepStale()", e);
        }
    }
}
