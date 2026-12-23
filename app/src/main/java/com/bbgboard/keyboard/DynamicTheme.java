package com.bbgboard.keyboard;

import android.annotation.TargetApi;
import android.content.Context;
import android.os.Build;

/**
 * The "Dynamic" theme (Material You): the keyboard takes its colors from the system palette,
 * which Android 12+ builds from the wallpaper. Light or dark follows the system.
 */
final class DynamicTheme {
    private DynamicTheme() {}

    static boolean available() {
        return Build.VERSION.SDK_INT >= 31;
    }

    /** Colors for one look: [shell, key, special key, pressed, label, sub label, enter, line, shadow, outline]. */
    static final int SHELL = 0, KEY = 1, SPECIAL = 2, PRESSED = 3, LABEL = 4, SUB = 5, ENTER = 6, LINE = 7,
            SHADOW = 8, OUTLINE = 9;

    @TargetApi(31)
    static int[] colors(Context c, boolean night) {
        return night ? new int[]{
                c.getColor(android.R.color.system_neutral1_900),
                c.getColor(android.R.color.system_neutral1_800),
                c.getColor(android.R.color.system_accent2_700),
                c.getColor(android.R.color.system_accent2_600),
                c.getColor(android.R.color.system_neutral1_100),
                c.getColor(android.R.color.system_neutral2_300),
                c.getColor(android.R.color.system_accent1_200),
                c.getColor(android.R.color.system_neutral2_800),
                c.getColor(android.R.color.system_neutral1_1000),
                c.getColor(android.R.color.system_neutral2_500),
        } : new int[]{
                c.getColor(android.R.color.system_neutral1_50),
                c.getColor(android.R.color.system_neutral1_10),
                c.getColor(android.R.color.system_accent2_100),
                c.getColor(android.R.color.system_accent2_200),
                c.getColor(android.R.color.system_neutral1_900),
                c.getColor(android.R.color.system_neutral2_600),
                c.getColor(android.R.color.system_accent1_600),
                c.getColor(android.R.color.system_neutral2_100),
                c.getColor(android.R.color.system_neutral2_200),
                c.getColor(android.R.color.system_neutral2_400),
        };
    }
}
