package com.bbgboard.keyboard;

import static org.robolectric.Shadows.shadowOf;

import android.os.Looper;

import java.lang.reflect.Field;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;

/** Waits until the keyboard has nothing left to do: its word lists are loaded, the suggestions are
 *  worked out and the main thread has shown them. No fixed pause, so the tests stay quick. */
final class Settle {
    private Settle() { }

    static void now(BlackBerryImeService ime) {
        try {
            // A result can ask for more work (a list that loaded refreshes the suggestions), so
            // it is settled after three quiet rounds in a row.
            int quiet = 0;
            for (int round = 0; quiet < 3 && round < 200; round++) {
                boolean busy = !shadowOf(Looper.getMainLooper()).isIdle();
                shadowOf(Looper.getMainLooper()).idle();
                busy |= waitForLoading();
                for (String name : new String[]{"predictionExecutor", "ioExecutor"}) {
                    Field f = BlackBerryImeService.class.getDeclaredField(name);
                    f.setAccessible(true);
                    ((ExecutorService) f.get(ime)).submit(() -> { }).get(30, TimeUnit.SECONDS);
                }
                busy |= !shadowOf(Looper.getMainLooper()).isIdle();
                shadowOf(Looper.getMainLooper()).idle();
                quiet = busy ? 0 : quiet + 1;
            }
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    private static boolean waitForLoading() throws InterruptedException {
        boolean waited = false;
        Thread[] all = new Thread[Thread.activeCount() + 32];
        int n = Thread.enumerate(all);
        for (int i = 0; i < n; i++) {
            String name = all[i].getName();
            if (name.equals("bkey-dict-load") || name.equals("bkey-engine-init")) {
                all[i].join(30_000);
                waited = true;
            }
        }
        return waited;
    }
}
