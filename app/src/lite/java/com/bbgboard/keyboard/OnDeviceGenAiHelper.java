package com.bbgboard.keyboard;

import android.content.Context;

import java.util.List;

/**
 * No-op Tier 1 stub for the lite (and play) flavors: keeps FOSS/offline builds free of
 * Google ML Kit GenAI dependencies while preserving identical call sites in WritingToolsEngine.
 */
final class OnDeviceGenAiHelper {
    private OnDeviceGenAiHelper() {}

    static List<String> tryRun(Context context, String text, int action, String langCode) {
        return null;
    }
}
