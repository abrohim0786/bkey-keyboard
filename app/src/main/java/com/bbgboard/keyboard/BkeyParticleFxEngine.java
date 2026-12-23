package com.bbgboard.keyboard;

import android.graphics.Canvas;
import android.graphics.Paint;

/**
 * Zero-allocation fixed-capacity primitive particle pool (max 96 active particles).
 * Uses parallel primitive arrays so rapid 120 WPM typing never triggers GC pauses.
 */
public final class BkeyParticleFxEngine {

    public static final int MAX_PARTICLES = 96;
    public static final float MAX_DT_SEC = 0.032f;

    public static final int STYLE_OFF = KeyboardPreferences.FX_PARTICLE_OFF;
    public static final int STYLE_NEON_SPARKS = KeyboardPreferences.FX_PARTICLE_NEON_SPARKS;
    public static final int STYLE_CYBER_CONFETTI = KeyboardPreferences.FX_PARTICLE_CYBER_CONFETTI;
    public static final int STYLE_SNOW_GLOW = KeyboardPreferences.FX_PARTICLE_SNOW_GLOW;
    public static final int STYLE_FIRE_EMBERS = KeyboardPreferences.FX_PARTICLE_FIRE_EMBERS;
    public static final int STYLE_SAKURA_PETALS = KeyboardPreferences.FX_PARTICLE_SAKURA_PETALS;
    public static final int STYLE_LIQUID_RIPPLE = KeyboardPreferences.FX_PARTICLE_LIQUID_RIPPLE;

    private static final int[] FIRE_COLORS = {0xFFFF6B00, 0xFFFF9E00, 0xFFFFD166, 0xFFFF3D00};
    private static final int[] CONFETTI_COLORS = {0xFF00F0FF, 0xFFFF00AA, 0xFF00FF87, 0xFFFFE600, 0xFFA855F7};
    private static final int[] SAKURA_COLORS = {0xFFFFB7C5, 0xFFFF8FAB, 0xFFFFE5EC, 0xFFFB6F92};
    private static final int[] SNOW_COLORS = {0xFFFFFFFF, 0xFFDBEAFE, 0xFFBAE6FD};

    public final float[] x = new float[MAX_PARTICLES];
    public final float[] y = new float[MAX_PARTICLES];
    public final float[] vx = new float[MAX_PARTICLES];
    public final float[] vy = new float[MAX_PARTICLES];
    public final float[] size = new float[MAX_PARTICLES];
    public final float[] alpha = new float[MAX_PARTICLES];
    public final float[] life = new float[MAX_PARTICLES];
    public final float[] maxLife = new float[MAX_PARTICLES];
    public final float[] rotation = new float[MAX_PARTICLES];
    public final float[] vRot = new float[MAX_PARTICLES];
    public final int[] color = new int[MAX_PARTICLES];
    public final int[] kind = new int[MAX_PARTICLES];

    private int activeCount = 0;
    private int rngState = 0x1337C0DE;

    private float nextRand() {
        // Fast deterministic Xorshift32 (zero allocations, no Math.random boxing)
        int s = rngState;
        s ^= (s << 13);
        s ^= (s >>> 17);
        s ^= (s << 5);
        rngState = s;
        return (s & 0x00FFFFFF) / (float) 0x01000000;
    }

    public int getActiveCount() {
        return activeCount;
    }

    public void clear() {
        activeCount = 0;
    }

    /**
     * Spawns particles centered at ({@code originX}, {@code originY}) scaled by {@code density}.
     * Pure math: safe to call in plain JVM unit tests with {@code density = 1f}.
     */
    public void spawn(float originX, float originY, int style, int intensity, int accentArgb, float density) {
        if (style == STYLE_OFF || !Float.isFinite(originX) || !Float.isFinite(originY)) {
            return;
        }
        float d = (Float.isFinite(density) && density > 0f) ? density : 1f;
        float clampedInt = Math.max(0.1f, Math.min(1.0f, intensity / 100f));
        int accentOpaque = accentArgb | 0xFF000000;

        if (style == STYLE_LIQUID_RIPPLE) {
            int ringCount = clampedInt > 0.65f ? 2 : 1;
            for (int i = 0; i < ringCount; i++) {
                int idx = allocSlot();
                x[idx] = originX;
                y[idx] = originY;
                vx[idx] = 0f;
                vy[idx] = 0f;
                size[idx] = (8f + i * 7f) * d;
                alpha[idx] = 0.85f - i * 0.2f;
                life[idx] = 0f;
                maxLife[idx] = 0.36f + i * 0.14f;
                rotation[idx] = 0f;
                vRot[idx] = (88f + clampedInt * 68f) * d; // ring expansion speed px/s
                color[idx] = accentOpaque;
                kind[idx] = style;
            }
            return;
        }

        int baseCount = Math.round(6f + clampedInt * 4f); // 6..10 particles per tap
        for (int i = 0; i < baseCount; i++) {
            int idx = allocSlot();
            float angle = nextRand() * (float) (Math.PI * 2.0);
            float speed = (55f + nextRand() * 115f) * (0.65f + clampedInt * 0.55f) * d;

            x[idx] = originX + (nextRand() - 0.5f) * 14f * d;
            y[idx] = originY + (nextRand() - 0.5f) * 10f * d;
            life[idx] = 0f;
            rotation[idx] = nextRand() * 360f;
            kind[idx] = style;
            alpha[idx] = 1f;

            switch (style) {
                case STYLE_NEON_SPARKS:
                    vx[idx] = (float) Math.cos(angle) * speed * 1.15f;
                    vy[idx] = (float) Math.sin(angle) * speed - 35f * d;
                    size[idx] = (2.4f + nextRand() * 2.4f) * d;
                    maxLife[idx] = 0.26f + nextRand() * 0.18f;
                    vRot[idx] = 0f;
                    color[idx] = accentOpaque;
                    break;
                case STYLE_CYBER_CONFETTI:
                    vx[idx] = (float) Math.cos(angle) * speed * 0.9f;
                    vy[idx] = -Math.abs((float) Math.sin(angle) * speed) - 40f * d;
                    size[idx] = (4.0f + nextRand() * 3.5f) * d;
                    maxLife[idx] = 0.48f + nextRand() * 0.28f;
                    vRot[idx] = (nextRand() - 0.5f) * 720f;
                    color[idx] = CONFETTI_COLORS[i % CONFETTI_COLORS.length];
                    break;
                case STYLE_SNOW_GLOW:
                    vx[idx] = (nextRand() - 0.5f) * 38f * d;
                    vy[idx] = (18f + nextRand() * 44f) * d;
                    size[idx] = (2.2f + nextRand() * 2.8f) * d;
                    maxLife[idx] = 0.65f + nextRand() * 0.40f;
                    vRot[idx] = 0f;
                    color[idx] = SNOW_COLORS[i % SNOW_COLORS.length];
                    break;
                case STYLE_FIRE_EMBERS:
                    vx[idx] = (nextRand() - 0.5f) * 52f * d;
                    vy[idx] = -(65f + nextRand() * 95f) * d;
                    size[idx] = (2.2f + nextRand() * 3.0f) * d;
                    maxLife[idx] = 0.42f + nextRand() * 0.30f;
                    vRot[idx] = 0f;
                    color[idx] = FIRE_COLORS[i % FIRE_COLORS.length];
                    break;
                case STYLE_SAKURA_PETALS:
                    vx[idx] = (nextRand() - 0.5f) * 60f * d;
                    vy[idx] = (-(25f + nextRand() * 35f) + nextRand() * 55f) * d;
                    size[idx] = (4.2f + nextRand() * 3.2f) * d;
                    maxLife[idx] = 0.70f + nextRand() * 0.42f;
                    vRot[idx] = (nextRand() - 0.5f) * 400f;
                    color[idx] = SAKURA_COLORS[i % SAKURA_COLORS.length];
                    break;
                default:
                    vx[idx] = 0f;
                    vy[idx] = 0f;
                    size[idx] = 2f * d;
                    maxLife[idx] = 0.2f;
                    vRot[idx] = 0f;
                    color[idx] = accentOpaque;
                    break;
            }
        }
    }

    private int allocSlot() {
        if (activeCount < MAX_PARTICLES) {
            return activeCount++;
        }
        // Overwrite oldest particle so activeCount never exceeds MAX_PARTICLES.
        int oldestIdx = 0;
        float maxRatio = -1f;
        for (int i = 0; i < MAX_PARTICLES; i++) {
            float r = life[i] / Math.max(0.001f, maxLife[i]);
            if (r > maxRatio) {
                maxRatio = r;
                oldestIdx = i;
            }
        }
        return oldestIdx;
    }

    /**
     * Advances particle simulation with delta-time clamped to {@code <= 0.032s}.
     * Returns {@code true} if particles remain active and another frame should be scheduled.
     */
    public boolean step(float rawDtSec, float density) {
        if (activeCount == 0) return false;
        float d = (Float.isFinite(density) && density > 0f) ? density : 1f;
        float dt = Float.isFinite(rawDtSec) ? Math.max(0f, Math.min(MAX_DT_SEC, rawDtSec)) : 0.016f;

        int i = 0;
        while (i < activeCount) {
            float nextLife = life[i] + dt;
            float maxL = maxLife[i];
            if (nextLife >= maxL) {
                int last = activeCount - 1;
                if (i != last) {
                    x[i] = x[last];
                    y[i] = y[last];
                    vx[i] = vx[last];
                    vy[i] = vy[last];
                    size[i] = size[last];
                    alpha[i] = alpha[last];
                    life[i] = life[last];
                    maxLife[i] = maxLife[last];
                    rotation[i] = rotation[last];
                    vRot[i] = vRot[last];
                    color[i] = color[last];
                    kind[i] = kind[last];
                }
                activeCount--;
                continue;
            }

            life[i] = nextLife;
            float progress = nextLife / maxL;
            int k = kind[i];

            if (k == STYLE_LIQUID_RIPPLE) {
                size[i] += vRot[i] * dt;
                alpha[i] = Math.max(0f, (1f - progress) * 0.85f);
            } else {
                float gravity = 240f * d;
                float drag = 0.96f;
                if (k == STYLE_FIRE_EMBERS) {
                    gravity = -90f * d;
                    drag = 0.98f;
                } else if (k == STYLE_SNOW_GLOW) {
                    gravity = 22f * d;
                    drag = 0.99f;
                } else if (k == STYLE_SAKURA_PETALS) {
                    gravity = 48f * d;
                    vx[i] += (float) Math.sin(nextLife * 10f + i) * 18f * d * dt;
                    drag = 0.98f;
                } else if (k == STYLE_NEON_SPARKS) {
                    gravity = 120f * d;
                    drag = 0.93f;
                }

                vy[i] += gravity * dt;
                vx[i] *= drag;
                x[i] += vx[i] * dt;
                y[i] += vy[i] * dt;
                rotation[i] += vRot[i] * dt;
                alpha[i] = Math.max(0f, 1f - progress * progress);
            }
            i++;
        }
        return activeCount > 0;
    }

    /** Renders all active particles using caller-owned pre-allocated Paint objects (zero allocations). */
    public void draw(Canvas canvas, Paint fillPaint, Paint strokePaint, float density) {
        if (activeCount == 0 || canvas == null) return;
        float d = (Float.isFinite(density) && density > 0f) ? density : 1f;

        for (int i = 0; i < activeCount; i++) {
            float a = alpha[i];
            if (a <= 0.01f) continue;
            int alphaByte = Math.max(0, Math.min(255, Math.round(a * 255f)));
            int c = color[i];
            float px = x[i];
            float py = y[i];
            float s = size[i];
            int k = kind[i];

            if (k == STYLE_LIQUID_RIPPLE) {
                strokePaint.setColor(c);
                strokePaint.setAlpha(alphaByte);
                strokePaint.setStrokeWidth(Math.max(1f * d, 2.4f * d * a));
                canvas.drawCircle(px, py, s, strokePaint);
            } else if (k == STYLE_NEON_SPARKS) {
                strokePaint.setColor(c);
                strokePaint.setAlpha(alphaByte);
                strokePaint.setStrokeWidth(Math.max(1f * d, s * 0.7f));
                canvas.drawLine(px, py, px - vx[i] * 0.035f, py - vy[i] * 0.035f, strokePaint);
            } else if (k == STYLE_CYBER_CONFETTI) {
                fillPaint.setColor(c);
                fillPaint.setAlpha(alphaByte);
                int save = canvas.save();
                canvas.rotate(rotation[i], px, py);
                canvas.drawRect(px - s * 0.65f, py - s * 0.30f, px + s * 0.65f, py + s * 0.30f, fillPaint);
                canvas.restoreToCount(save);
            } else if (k == STYLE_SAKURA_PETALS) {
                fillPaint.setColor(c);
                fillPaint.setAlpha(alphaByte);
                int save = canvas.save();
                canvas.rotate(rotation[i], px, py);
                canvas.drawOval(px - s * 0.75f, py - s * 0.42f, px + s * 0.75f, py + s * 0.42f, fillPaint);
                canvas.restoreToCount(save);
            } else {
                // SNOW_GLOW / FIRE_EMBERS
                fillPaint.setColor(c);
                fillPaint.setAlpha(alphaByte);
                canvas.drawCircle(px, py, s * (0.45f + 0.55f * a), fillPaint);
            }
        }
    }
}
