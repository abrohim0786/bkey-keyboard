package com.bbgboard.keyboard;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import java.lang.reflect.Field;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/** The error log people share uses short class names, in its tags and in the error's place. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class ErrorLogNamesTest {

    @Test
    public void sharedLogUsesShortNames() throws Exception {
        Context ctx = RuntimeEnvironment.getApplication();
        // The logger keeps the first app it saw, which may belong to an earlier test.
        Field kept = AppLogger.class.getDeclaredField("appCtx");
        kept.setAccessible(true);
        kept.set(null, null);
        AppLogger.init(ctx);
        AppLogger.clearLog(ctx);
        String cls = BlackBerryImeService.class.getSimpleName();
        Exception e = new IllegalStateException("x");
        e.setStackTrace(new StackTraceElement[] {
                new StackTraceElement(BlackBerryImeService.class.getName(), "run", cls + ".java", 12)});
        AppLogger.log(cls, "run()", e);
        String log = AppLogger.readLog(ctx);
        assertTrue(log, log.contains("[ImeService] run()"));
        assertTrue(log, log.contains("com.bbgboard.keyboard.ImeService.run(ImeService.java:12)"));
        assertFalse(log, log.contains(cls));
    }
}
