package com.bbgboard.keyboard;

import android.content.Context;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FileWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class AppLogger {

    private static final String LOG_FILE_NAME = "bkey_error_log.txt";
    private static final long MAX_LOG_SIZE_BYTES = 150 * 1024L;
    private static final Object FILE_LOCK = new Object();
    private static final ExecutorService LOG_EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "bkey-logger");
        t.setDaemon(true);
        // Never recurse back into AppLogger if the logger thread itself fails.
        t.setUncaughtExceptionHandler((th, e) -> { });
        return t;
    });
    private static volatile Context appCtx;

    // A bug that throws from inside a draw/layout/touch callback can end up re-throwing
    // on every single frame (one real case: ~180 identical NPEs logged in ~3 seconds,
    // which froze the UI thread outright since every log() call here used to do blocking
    // synchronous file I/O). Logging is meant to be a safety net, not something that
    // can itself cause the freeze it's trying to record -- so an identical tag+message
    // repeated faster than this window is dropped after the first one, with a single
    // summary line once things go quiet instead of one disk write per occurrence, and
    // disk writes run asynchronously on LOG_EXECUTOR.
    private static final long REPEAT_SUPPRESS_WINDOW_MS = 1000L;
    private static String lastKey;
    private static long lastLogUptimeMs;
    private static int suppressedSinceLastWrite;

    private AppLogger() {
    }

    public static void init(Context context) {
        if (appCtx == null && context != null) {
            appCtx = context.getApplicationContext();
        }
    }

    /**
     * For the app's own background threads: an error there is written to the log instead of
     * closing the keyboard (an uncaught error on any thread ends the whole app on Android).
     */
    public static final Thread.UncaughtExceptionHandler BACKGROUND_HANDLER =
            (thread, e) -> log("Background", thread.getName(), e);

    public static void log(String tag, String message, Throwable t) {
        final Context ctx = appCtx;
        if (ctx == null) return;
        try {
            long now = android.os.SystemClock.uptimeMillis();
            String key = tag + '\u0001' + message + '\u0001' + (t != null ? t.getClass().getName() : "");
            final String msgToWrite;
            synchronized (AppLogger.class) {
                if (key.equals(lastKey) && (now - lastLogUptimeMs) < REPEAT_SUPPRESS_WINDOW_MS) {
                    suppressedSinceLastWrite++;
                    lastLogUptimeMs = now;
                    return;
                }
                int suppressed = suppressedSinceLastWrite;
                lastKey = key;
                lastLogUptimeMs = now;
                suppressedSinceLastWrite = 0;
                msgToWrite = suppressed > 0 ? (message + " (+" + suppressed + " repeats suppressed)") : message;
            }
            final String entry = formatEntry(tag, msgToWrite, t);
            LOG_EXECUTOR.execute(() -> logInternal(ctx, entry));
        } catch (Exception ignored) {
        }
    }

    private static String formatEntry(String tag, String message, Throwable t) {
        String time = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date());
        StringBuilder sb = new StringBuilder();
        sb.append(time).append(" [").append(tag).append("] ").append(message);
        if (t != null) {
            sb.append(" — ").append(t.getClass().getSimpleName());
            if (t.getMessage() != null) sb.append(": ").append(t.getMessage());
            StackTraceElement[] trace = t.getStackTrace();
            if (trace.length > 0) {
                sb.append(" @ ").append(trace[0].toString());
            }
        }
        sb.append('\n');
        return sb.toString();
    }

    private static void logInternal(Context ctx, String entry) {
        synchronized (FILE_LOCK) {
            try {
                File f = new File(ctx.getFilesDir(), LOG_FILE_NAME);
                if (f.exists() && f.length() > MAX_LOG_SIZE_BYTES) {
                    trimLogFile(f);
                }
                try (FileWriter fw = new FileWriter(f, true)) {
                    fw.write(entry);
                }
            } catch (IOException ignored) {
            }
        }
    }

    private static void flushPending() {
        try {
            LOG_EXECUTOR.submit(() -> { }).get(2, java.util.concurrent.TimeUnit.SECONDS);
        } catch (Exception ignored) {
        }
    }

    public static String readLog(Context context) {
        flushPending();
        Context ctx = context != null ? context : appCtx;
        if (ctx == null) return "";
        synchronized (FILE_LOCK) {
            File f = new File(ctx.getFilesDir(), LOG_FILE_NAME);
            if (!f.exists()) return "";
            try (FileInputStream fis = new FileInputStream(f)) {
                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                byte[] buf = new byte[4096];
                int n;
                while ((n = fis.read(buf)) != -1) bos.write(buf, 0, n);
                // Shown and shared with short class names: ImeService, KeyboardView.
                return new String(bos.toByteArray(), StandardCharsets.UTF_8).replace("BlackBerry", "");
            } catch (IOException e) {
                return "";
            }
        }
    }

    public static void clearLog(Context context) {
        flushPending();
        Context ctx = context != null ? context : appCtx;
        if (ctx == null) return;
        synchronized (FILE_LOCK) {
            File f = new File(ctx.getFilesDir(), LOG_FILE_NAME);
            if (f.exists()) f.delete();
        }
    }

    private static void trimLogFile(File f) {
        try {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            try (FileInputStream fis = new FileInputStream(f)) {
                byte[] buf = new byte[4096];
                int n;
                while ((n = fis.read(buf)) != -1) bos.write(buf, 0, n);
            }
            String content = new String(bos.toByteArray(), StandardCharsets.UTF_8);
            int cut = content.length() / 2;
            int nl = content.indexOf('\n', cut);
            String kept = nl >= 0 ? content.substring(nl + 1) : content.substring(Math.min(cut, content.length()));
            try (FileOutputStream fos = new FileOutputStream(f, false)) {
                fos.write(kept.getBytes(StandardCharsets.UTF_8));
            }
        } catch (IOException ignored) {
        }
    }
}
