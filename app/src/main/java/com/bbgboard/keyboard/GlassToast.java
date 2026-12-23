package com.bbgboard.keyboard;

import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;

/**
 * The look shared by the app's and the keyboard's toasts: a translucent pill that follows the
 * screen behind it (white glass with dark text on light screens, dark glass with light text on
 * dark ones), with a hairline edge and a soft highlight along the top.
 */
final class GlassToast {
    private GlassToast() {}

    static Drawable background(float density, float radiusDp, boolean dark) {
        float radius = radiusDp * density;
        GradientDrawable fill = new GradientDrawable();
        fill.setColor(dark ? 0xE02B2D34 : 0xE0FFFFFF);
        fill.setCornerRadius(radius);
        fill.setStroke(Math.max(1, Math.round(density)), dark ? 0x24FFFFFF : 0x14000000);
        GradientDrawable shine = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{dark ? 0x1AFFFFFF : 0x59FFFFFF, 0x00FFFFFF, 0x00FFFFFF});
        shine.setCornerRadius(radius);
        return new LayerDrawable(new Drawable[]{fill, shine});
    }

    static int textColor(boolean dark) {
        return dark ? 0xFFF5F6F8 : 0xFF111827;
    }
}
