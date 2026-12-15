package com.bbgboard.keyboard;

import android.content.Context;

/**
 * No-op stub for {@code lite} and {@code play} flavors (no ML Kit or camera dependencies).
 */
final class BkeyCameraOcrHelper {

    private BkeyCameraOcrHelper() {}

    static boolean isSupported() {
        return false;
    }

    static boolean launchCameraOcr(Context context) {
        return false;
    }

    static String consumePendingText() {
        return null;
    }
}
