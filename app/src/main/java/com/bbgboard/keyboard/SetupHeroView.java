package com.bbgboard.keyboard;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.View;

/**
 * The animated picture at the top of the two setup pages: a blue-to-violet card with drifting
 * light, a small keyboard whose keys light up in a wave, and above it either the system keyboard
 * list with bkey being switched on (step 1) or the keyboard picker with bkey being chosen (step 2).
 */
final class SetupHeroView extends View {
    private final int step;
    private final float d;
    private final boolean moving;
    private final long start = SystemClock.uptimeMillis();

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final Path clip = new Path();
    private LinearGradient bg;
    private int bgW = -1, bgH = -1;

    SetupHeroView(Context c, int step) {
        super(c);
        this.step = step;
        this.d = c.getResources().getDisplayMetrics().density;
        float scale = 1f;
        try {
            scale = android.provider.Settings.Global.getFloat(c.getContentResolver(),
                    android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f);
        } catch (Exception ignored) {
        }
        moving = scale > 0f; // "Remove animations" on: a still picture
        stroke.setStyle(Paint.Style.STROKE);
        text.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
    }

    private float t() {
        return moving ? (SystemClock.uptimeMillis() - start) / 1000f : 1.2f;
    }

    private static float smooth(float a, float b, float x) {
        float k = Math.max(0f, Math.min(1f, (x - a) / (b - a)));
        return k * k * (3f - 2f * k);
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        float t = t();
        float rad = 28f * d;

        clip.reset();
        r.set(0, 0, w, h);
        clip.addRoundRect(r, rad, rad, Path.Direction.CW);
        c.save();
        c.clipPath(clip);

        if (bg == null || bgW != (int) w || bgH != (int) h) {
            bgW = (int) w;
            bgH = (int) h;
            bg = new LinearGradient(0, 0, w, h,
                    new int[]{0xFF1D4ED8, 0xFF4F46E5, 0xFF7C3AED}, null, Shader.TileMode.CLAMP);
        }
        // A paint with a shader still takes its alpha from its colour: keep it opaque, or the
        // card fades whenever the last thing drawn in the previous frame was see-through.
        fill.setColor(Color.BLACK);
        fill.setShader(bg);
        c.drawRect(0, 0, w, h, fill);
        fill.setShader(null);

        // Drifting soft lights.
        drawGlow(c, w * (0.18f + 0.06f * (float) Math.sin(t * 0.7f)), h * (0.22f + 0.05f * (float) Math.cos(t * 0.9f)), w * 0.42f, 0x40FFFFFF);
        drawGlow(c, w * (0.86f + 0.05f * (float) Math.cos(t * 0.6f)), h * (0.70f + 0.06f * (float) Math.sin(t * 0.8f)), w * 0.50f, 0x33F0ABFC);
        drawGlow(c, w * (0.55f + 0.08f * (float) Math.sin(t * 0.5f)), h * 1.05f, w * 0.45f, 0x2693C5FD);

        drawKeyboard(c, w, h, t);
        if (step == 1) drawEnableCard(c, w, h, t);
        else drawPickerCard(c, w, h, t);

        c.restore();
        if (moving && isShown()) postInvalidateOnAnimation();
    }

    private void drawGlow(Canvas c, float x, float y, float radius, int color) {
        fill.setShader(new RadialGradient(x, y, radius, color, color & 0x00FFFFFF, Shader.TileMode.CLAMP));
        c.drawCircle(x, y, radius, fill);
        fill.setShader(null);
    }

    /** A small keyboard near the bottom; its keys light up in a wave from left to right. */
    private void drawKeyboard(Canvas c, float w, float h, float t) {
        float kw = w * 0.80f, kh = h * 0.36f;
        float left = (w - kw) / 2f;
        float top = h * 0.58f + (float) Math.sin(t * 1.6f) * 3f * d;
        r.set(left, top, left + kw, top + kh);
        fill.setColor(0x1FFFFFFF);
        c.drawRoundRect(r, 16f * d, 16f * d, fill);
        stroke.setStrokeWidth(1f * d);
        stroke.setColor(0x33FFFFFF);
        c.drawRoundRect(r, 16f * d, 16f * d, stroke);

        int[] counts = {10, 9, 7};
        float pad = 8f * d, gap = 4f * d;
        float rowH = (kh - pad * 2f - gap * 3f) / 4f;
        float cellW = (kw - pad * 2f - gap * 9f) / 10f;
        for (int row = 0; row < 3; row++) {
            int n = counts[row];
            float rowW = n * cellW + (n - 1) * gap;
            float x0 = left + (kw - rowW) / 2f;
            float y0 = top + pad + row * (rowH + gap);
            for (int i = 0; i < n; i++) {
                float wave = (float) Math.sin(t * 3.2f - i * 0.55f - row * 0.9f);
                float lit = (float) Math.pow(Math.max(0f, wave), 6);
                int a = (int) (255 * (0.20f + 0.45f * lit));
                fill.setColor(Color.argb(a, 255, 255, 255));
                r.set(x0 + i * (cellW + gap), y0, x0 + i * (cellW + gap) + cellW, y0 + rowH);
                c.drawRoundRect(r, 5f * d, 5f * d, fill);
            }
        }
        // Space bar
        float y0 = top + pad + 3 * (rowH + gap);
        fill.setColor(0x33FFFFFF);
        r.set(left + kw * 0.28f, y0, left + kw * 0.72f, y0 + rowH);
        c.drawRoundRect(r, 5f * d, 5f * d, fill);
    }

    /** Step 1: a row of the system keyboard list, with bkey's switch turning on. */
    private void drawEnableCard(Canvas c, float w, float h, float t) {
        float cw = w * 0.80f, ch = 62f * d;
        float left = (w - cw) / 2f;
        float top = h * 0.16f;
        float cycle = 3.2f;
        float p = moving ? (t % cycle) / cycle : 1f;
        float on = moving ? smooth(0.25f, 0.42f, p) * (1f - smooth(0.90f, 0.99f, p)) : 1f;
        // The row lifts a little when the switch flips on.
        float lift = on * 2f * d;
        drawCard(c, left, top - lift, cw, ch);

        // App mark and name
        float cy = top - lift + ch / 2f;
        fill.setColor(Color.WHITE);
        r.set(left + 14f * d, cy - 15f * d, left + 44f * d, cy + 15f * d);
        c.drawRoundRect(r, 9f * d, 9f * d, fill);
        text.setColor(0xFF4F46E5);
        text.setTextSize(15f * d);
        text.setTextAlign(Paint.Align.CENTER);
        c.drawText("b", r.centerX(), cy + 5.5f * d, text);
        text.setColor(Color.WHITE);
        text.setTextSize(16f * d);
        text.setTextAlign(Paint.Align.LEFT);
        c.drawText("bkey", left + 56f * d, cy + 6f * d, text);

        // Switch
        float sw = 48f * d, sh = 28f * d;
        float sx = left + cw - sw - 16f * d, sy = cy - sh / 2f;
        int off = 0x40FFFFFF, onC = 0xFF34D399;
        fill.setColor(blend(off, onC, on));
        r.set(sx, sy, sx + sw, sy + sh);
        c.drawRoundRect(r, sh / 2f, sh / 2f, fill);
        float knobR = sh / 2f - 3.5f * d;
        float kx = sx + sh / 2f + (sw - sh) * on;
        fill.setColor(0x33000000);
        c.drawCircle(kx, cy + 1.2f * d, knobR, fill);
        fill.setColor(Color.WHITE);
        c.drawCircle(kx, cy, knobR, fill);

        // A ripple when it turns on
        float rp = smooth(0.25f, 0.6f, p);
        if (moving && rp > 0f && rp < 1f) {
            stroke.setStrokeWidth(2f * d);
            stroke.setColor(Color.argb((int) (150 * (1f - rp)), 255, 255, 255));
            c.drawCircle(kx, cy, knobR + rp * 26f * d, stroke);
        }
    }

    /** Step 2: the keyboard picker, with bkey's choice filling in and a check popping up. */
    private void drawPickerCard(Canvas c, float w, float h, float t) {
        float cw = w * 0.80f, rowH = 40f * d;
        float ch = rowH * 2f + 16f * d;
        float left = (w - cw) / 2f;
        float top = h * 0.08f;
        float cycle = 3.0f;
        float p = moving ? (t % cycle) / cycle : 1f;
        float pick = moving ? smooth(0.22f, 0.38f, p) * (1f - smooth(0.90f, 0.99f, p)) : 1f;
        drawCard(c, left, top, cw, ch);

        for (int i = 0; i < 2; i++) {
            float ry = top + 8f * d + i * rowH;
            float cy = ry + rowH / 2f;
            boolean mine = i == 1;
            if (mine && pick > 0f) {
                fill.setColor(Color.argb((int) (40 * pick), 255, 255, 255));
                r.set(left + 6f * d, ry + 2f * d, left + cw - 6f * d, ry + rowH - 2f * d);
                c.drawRoundRect(r, 12f * d, 12f * d, fill);
            }
            // Radio
            float rx = left + 24f * d;
            stroke.setStrokeWidth(2f * d);
            stroke.setColor(mine ? blend(0x99FFFFFF, Color.WHITE, pick) : 0x66FFFFFF);
            c.drawCircle(rx, cy, 8f * d, stroke);
            if (mine && pick > 0f) {
                fill.setColor(Color.WHITE);
                c.drawCircle(rx, cy, 4.5f * d * overshoot(pick), fill);
            }
            if (mine) {
                text.setColor(Color.WHITE);
                text.setTextSize(15f * d);
                text.setTextAlign(Paint.Align.LEFT);
                c.drawText("bkey", rx + 20f * d, cy + 5.5f * d, text);
            } else {
                // Another keyboard: a plain bar, no name.
                fill.setColor(0x40FFFFFF);
                r.set(rx + 20f * d, cy - 4f * d, rx + 92f * d, cy + 4f * d);
                c.drawRoundRect(r, 4f * d, 4f * d, fill);
            }
        }

        // Check badge popping up at the card's corner
        float pop = moving ? smooth(0.36f, 0.50f, p) * (1f - smooth(0.90f, 0.99f, p)) : 1f;
        if (pop > 0f) {
            float bx = left + cw - 26f * d, by = top + 8f * d + rowH * 1.5f;
            float br = 13f * d * overshoot(pop);
            fill.setColor(0xFF34D399);
            c.drawCircle(bx, by, br, fill);
            stroke.setStrokeWidth(2.4f * d);
            stroke.setStrokeCap(Paint.Cap.ROUND);
            stroke.setStrokeJoin(Paint.Join.ROUND);
            stroke.setColor(Color.WHITE);
            Path check = new Path();
            float s = br / (13f * d);
            check.moveTo(bx - 5f * d * s, by + 0.5f * d * s);
            check.lineTo(bx - 1.5f * d * s, by + 4f * d * s);
            check.lineTo(bx + 5.5f * d * s, by - 3.5f * d * s);
            c.drawPath(check, stroke);
        }
    }

    private void drawCard(Canvas c, float left, float top, float cw, float ch) {
        fill.setColor(0x14000000);
        r.set(left, top + 4f * d, left + cw, top + ch + 4f * d);
        c.drawRoundRect(r, 18f * d, 18f * d, fill);
        fill.setColor(0x2EFFFFFF);
        r.set(left, top, left + cw, top + ch);
        c.drawRoundRect(r, 18f * d, 18f * d, fill);
        stroke.setStrokeWidth(1f * d);
        stroke.setColor(0x4DFFFFFF);
        c.drawRoundRect(r, 18f * d, 18f * d, stroke);
    }

    /** 0..1 with a small bounce past 1, for things popping in. */
    private static float overshoot(float x) {
        float k = 1.7f;
        float y = x - 1f;
        return y * y * ((k + 1f) * y + k) + 1f;
    }

    private static int blend(int a, int b, float f) {
        f = Math.max(0f, Math.min(1f, f));
        return Color.argb(
                Math.round(Color.alpha(a) + (Color.alpha(b) - Color.alpha(a)) * f),
                Math.round(Color.red(a) + (Color.red(b) - Color.red(a)) * f),
                Math.round(Color.green(a) + (Color.green(b) - Color.green(a)) * f),
                Math.round(Color.blue(a) + (Color.blue(b) - Color.blue(a)) * f));
    }
}
