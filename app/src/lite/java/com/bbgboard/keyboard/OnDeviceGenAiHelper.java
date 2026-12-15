package com.bbgboard.keyboard;

import android.content.Context;

import java.util.List;

/**
 * No-op stub for {@code lite} and {@code play} flavors (zero Google ML Kit dependencies).
 */
final class OnDeviceGenAiHelper {

    private OnDeviceGenAiHelper() {}

    static boolean isSupported() {
        return false;
    }

    static List<String> run(Context context, String text, int action) {
        return null;
    }
}
