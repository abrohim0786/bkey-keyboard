package com.bbgboard.keyboard;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.Typeface;

/**
 * Draws a word sticker: bold words with a colour gradient, a dark edge, a wide white border, a
 * soft shadow, a light shine on the upper half and a small tilt. Lemonada Bold (OFL, in assets) is
 * used when it has every letter (Arabic, Persian, Urdu, Latin); other scripts use the system's bold.
 */
final class StickerRenderer {
    private StickerRenderer() {}

    /** Sent stickers are 512 px square, the usual size for messaging apps. */
    static final int SEND_SIZE = 512;

    /** Gradient top, gradient bottom and edge colour, taken in turn by the stickers. */
    private static final int[][] COLORS = {
            {0xFFFFB347, 0xFFFF5E3A, 0xFFB3261E},
            {0xFFFFE259, 0xFFFFA751, 0xFFA85A00},
            {0xFFFFD1A6, 0xFFFF7E5F, 0xFF8E2A1A},
            {0xFF7EE8A2, 0xFF1FA971, 0xFF0B5E3B},
            {0xFF6DD5FA, 0xFF2979FF, 0xFF0D3B8C},
            {0xFFC471F5, 0xFF7B2FF7, 0xFF3F0F8C},
            {0xFFFF9A9E, 0xFFF54EA2, 0xFF8C1650},
            {0xFF84FAB0, 0xFF26A69A, 0xFF0B4F4A},
    };

    private static Typeface display;

    private static Typeface displayFont(Context c) {
        if (display == null) {
            try {
                display = Typeface.createFromAsset(c.getAssets(), "fonts/lemonada_bold.ttf");
            } catch (Exception e) {
                display = Typeface.DEFAULT_BOLD;
            }
        }
        return display;
    }

    /** Paint.hasGlyph takes one character (one cluster) at a time, so each one is checked. */
    private static boolean hasAllGlyphs(Paint p, String text) {
        for (int i = 0; i < text.length(); ) {
            int cp = text.codePointAt(i);
            int n = Character.charCount(cp);
            if (!Character.isWhitespace(cp) && !p.hasGlyph(text.substring(i, i + n))) return false;
            i += n;
        }
        return true;
    }

    /** The sticker without the clear margin around it (for a preview that fills its space). */
    static Bitmap trimmed(Bitmap b) {
        int w = b.getWidth(), h = b.getHeight();
        int[] px = new int[w * h];
        b.getPixels(px, 0, w, 0, 0, w, h);
        int left = w, top = h, right = -1, bottom = -1;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if ((px[y * w + x] >>> 24) > 8) {
                    if (x < left) left = x;
                    if (x > right) right = x;
                    if (y < top) top = y;
                    if (y > bottom) bottom = y;
                }
            }
        }
        if (right < left || bottom < top) return b;
        return Bitmap.createBitmap(b, left, top, right - left + 1, bottom - top + 1);
    }

    /** How many color sets there are; a sticker's index picks one (index mod this). */
    static int colorCount() {
        return COLORS.length;
    }

    static Bitmap render(Context c, String text, int index, int size) {
        Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);
        float k = size / 512f;

        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setTypeface(displayFont(c));
        if (!hasAllGlyphs(p, text)) {
            p.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        }
        boolean rtl = isRtl(text);

        // One line, or two when one line would leave the words small.
        String[] lines = {text};
        float ts = fitSize(p, lines, k);
        int space = middleSpace(text);
        if (ts < 150f * k && space > 0) {
            String[] two = {text.substring(0, space).trim(), text.substring(space + 1).trim()};
            float ts2 = fitSize(p, two, k);
            if (ts2 > ts) { lines = two; ts = ts2; }
        }
        p.setTextSize(ts);
        Paint.FontMetrics fm = p.getFontMetrics();
        float lineH = (fm.descent - fm.ascent) * 0.92f;
        float blockH = lineH * lines.length;
        float top = (size - blockH) / 2f;

        int[] col = COLORS[Math.floorMod(index, COLORS.length)];
        canvas.rotate(index % 2 == 0 ? -6f : 5f, size / 2f, size / 2f);

        Paint shadow = layer(p, Paint.Style.FILL_AND_STROKE, 44f * k, 0x5A000000);
        shadow.setMaskFilter(new BlurMaskFilter(10f * k, BlurMaskFilter.Blur.NORMAL));
        Paint border = layer(p, Paint.Style.FILL_AND_STROKE, 44f * k, Color.WHITE);
        Paint edge = layer(p, Paint.Style.FILL_AND_STROKE, 12f * k, col[2]);
        Paint fill = layer(p, Paint.Style.FILL, 0f, Color.WHITE);
        fill.setShader(new LinearGradient(0, top, 0, top + blockH, col[0], col[1], Shader.TileMode.CLAMP));
        Paint shine = layer(p, Paint.Style.FILL, 0f, 0x37FFFFFF);

        for (int pass = 0; pass < 5; pass++) {
            for (int i = 0; i < lines.length; i++) {
                String line = lines[i];
                float w = p.measureText(line);
                float x = (size - w) / 2f;
                float y = top + lineH * i - fm.ascent * 0.96f;
                switch (pass) {
                    case 0: draw(canvas, line, x + 6f * k, y + 10f * k, rtl, shadow); break;
                    case 1: draw(canvas, line, x, y, rtl, border); break;
                    case 2: draw(canvas, line, x, y, rtl, edge); break;
                    case 3: draw(canvas, line, x, y, rtl, fill); break;
                    default:
                        canvas.save();
                        canvas.clipRect(0, 0, size, y + (fm.ascent * 0.42f));
                        draw(canvas, line, x, y, rtl, shine);
                        canvas.restore();
                }
            }
        }
        return bmp;
    }

    private static Paint layer(Paint base, Paint.Style style, float stroke, int color) {
        Paint l = new Paint(base);
        l.setStyle(style);
        l.setStrokeWidth(stroke);
        l.setStrokeJoin(Paint.Join.ROUND);
        l.setStrokeCap(Paint.Cap.ROUND);
        l.setColor(color);
        return l;
    }

    private static void draw(Canvas c, String s, float x, float y, boolean rtl, Paint p) {
        c.drawTextRun(s, 0, s.length(), 0, s.length(), x, y, rtl, p);
    }

    /** The largest size at which every line fits the sticker's middle. */
    private static float fitSize(Paint p, String[] lines, float k) {
        float maxW = 380f * k, maxH = 340f * k;
        float s = 260f * k;
        while (s > 20f * k) {
            p.setTextSize(s);
            Paint.FontMetrics fm = p.getFontMetrics();
            float h = (fm.descent - fm.ascent) * 0.92f * lines.length;
            float w = 0;
            for (String l : lines) w = Math.max(w, p.measureText(l));
            if (w <= maxW && h <= maxH) return s;
            s -= 6f * k;
        }
        return s;
    }

    /** The space nearest the middle of the words, or -1. */
    private static int middleSpace(String s) {
        int best = -1, mid = s.length() / 2;
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) == ' ' && (best < 0 || Math.abs(i - mid) < Math.abs(best - mid))) best = i;
        }
        return best;
    }

    private static boolean isRtl(String s) {
        for (int i = 0; i < s.length(); i++) {
            byte d = Character.getDirectionality(s.charAt(i));
            if (d == Character.DIRECTIONALITY_RIGHT_TO_LEFT || d == Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC) return true;
            if (d == Character.DIRECTIONALITY_LEFT_TO_RIGHT) return false;
        }
        return false;
    }
}
