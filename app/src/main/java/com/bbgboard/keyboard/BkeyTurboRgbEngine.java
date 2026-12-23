package com.bbgboard.keyboard;

/**
 * Typing-Speed Reactive Turbo RGB engine.
 *
 * <p>Uses a lock-free, fixed-size ring buffer of recent key-press timestamps to compute smoothed
 * keys-per-second (KPS) and words-per-minute (WPM) with exponential moving average decay. Zero
 * heap allocations occur during stepping or sampling.
 */
public final class BkeyTurboRgbEngine {

    public static final int RING_CAPACITY = 32;
    public static final int SENSITIVITY_CHILL = KeyboardPreferences.TURBO_RGB_CHILL;
    public static final int SENSITIVITY_BALANCED = KeyboardPreferences.TURBO_RGB_BALANCED;
    public static final int SENSITIVITY_OVERDRIVE = KeyboardPreferences.TURBO_RGB_OVERDRIVE;

    private static final long WINDOW_MS = 1500L;
    private static final long IDLE_HOLD_MS = 300L;
    private static final long IDLE_CLEAR_MS = 1250L;

    private final long[] timestamps = new long[RING_CAPACITY];
    private int writeIdx = 0;
    private int sampleCount = 0;
    private long lastStepMs = -1L;
    private long lastTapMs = -1L;

    private boolean enabled = true;
    private int sensitivity = SENSITIVITY_BALANCED;
    private float energy = 0f;
    private float smoothedKps = 0f;

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
        if (!enabled) {
            energy = 0f;
            smoothedKps = 0f;
        }
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setSensitivity(int level) {
        if (level < SENSITIVITY_CHILL) {
            this.sensitivity = SENSITIVITY_CHILL;
        } else if (level > SENSITIVITY_OVERDRIVE) {
            this.sensitivity = SENSITIVITY_OVERDRIVE;
        } else {
            this.sensitivity = level;
        }
    }

    public int getSensitivity() {
        return sensitivity;
    }

    public void reset() {
        for (int i = 0; i < RING_CAPACITY; i++) {
            timestamps[i] = 0L;
        }
        writeIdx = 0;
        sampleCount = 0;
        lastStepMs = -1L;
        lastTapMs = -1L;
        energy = 0f;
        smoothedKps = 0f;
    }

    /** Records a key press at the provided monotonic uptime timestamp (ms). */
    public void recordKeyPress(long nowMs) {
        if (!enabled || nowMs < 0L) return;
        timestamps[writeIdx] = nowMs;
        writeIdx = (writeIdx + 1) % RING_CAPACITY;
        if (sampleCount < RING_CAPACITY) {
            sampleCount++;
        }
        lastTapMs = nowMs;
        if (lastStepMs < 0L || nowMs < lastStepMs) {
            lastStepMs = nowMs;
        }
        step(nowMs);
    }

    /** Advances EMA smoothing and idle decay up to {@code nowMs}. Zero allocations. */
    public float step(long nowMs) {
        if (!enabled || nowMs < 0L) {
            energy = 0f;
            smoothedKps = 0f;
            return 0f;
        }

        long rawDtMs = (lastStepMs < 0L) ? 16L : (nowMs - lastStepMs);
        long dtMs = Math.max(0L, Math.min(250L, rawDtMs));
        lastStepMs = nowMs;

        int recentCount = 0;
        for (int i = 0; i < sampleCount; i++) {
            long ts = timestamps[i];
            long age = nowMs - ts;
            if (ts > 0L && age >= 0L && age <= WINDOW_MS) {
                recentCount++;
            }
        }

        float rawKps = recentCount > 0 ? recentCount / (WINDOW_MS / 1000f) : 0f;
        long idleMs = lastTapMs < 0L ? 99_999L : Math.max(0L, nowMs - lastTapMs);

        // Sensitivity maps KPS threshold for full turbo overdrive:
        // Chill ~10 KPS (120 WPM), Balanced ~7.5 KPS (90 WPM), Overdrive ~5.0 KPS (60 WPM).
        float fullKps = (sensitivity == SENSITIVITY_CHILL)
                ? 10.0f
                : (sensitivity == SENSITIVITY_OVERDRIVE ? 5.0f : 7.5f);

        float dtSec = dtMs / 1000f;
        float kpsAlpha = (float) (1.0 - Math.exp(-dtSec / 0.18));
        smoothedKps = sanitize(smoothedKps + (rawKps - smoothedKps) * kpsAlpha);

        float targetEnergy = clamp01(smoothedKps / fullKps);
        if (idleMs > IDLE_HOLD_MS) {
            float decay = (float) Math.exp(-(idleMs - IDLE_HOLD_MS) / 280.0);
            targetEnergy *= decay;
        }
        if (idleMs > IDLE_CLEAR_MS) {
            targetEnergy = 0f;
            smoothedKps *= (float) Math.exp(-dtSec / 0.12);
            if (smoothedKps < 0.02f) {
                smoothedKps = 0f;
            }
        }

        double tau = targetEnergy > energy ? 0.09 : 0.24;
        float energyAlpha = (float) (1.0 - Math.exp(-dtSec / tau));
        energy = clamp01(energy + (targetEnergy - energy) * energyAlpha);
        if (energy < 0.004f && idleMs > 1000L) {
            energy = 0f;
        }
        return energy;
    }

    /** Normalized typing-speed energy in [0.0f, 1.0f]. */
    public float getEnergy() {
        return clamp01(energy);
    }

    /** Smoothed keys-per-second (>= 0). */
    public float getKps() {
        return Math.max(0f, sanitize(smoothedKps));
    }

    /** Estimated live words-per-minute (assuming 5 chars per word). */
    public int getWpm() {
        return Math.round(getKps() * 12f);
    }

    /** RGB wave/glow phase speed multiplier in [1.0f, 2.6f]. */
    public float getSpeedMultiplier() {
        return 1.0f + getEnergy() * 1.6f;
    }

    /** Extra glow intensity boost in [0.0f, 1.0f]. */
    public float getGlowBoost() {
        return getEnergy();
    }

    /** Highlight warmth shift in [0.0f, 1.0f] (cool cyan -> magenta/gold overdrive). */
    public float getWarmthShift() {
        return clamp01((getEnergy() - 0.15f) / 0.85f);
    }

    public boolean isActive() {
        return enabled && energy > 0.005f;
    }

    /** Pure ARGB warmth blend without Android Color dependency so JVM unit tests work directly. */
    public static int blendWarmColor(int baseArgb, float warmth) {
        float t = clamp01(warmth);
        if (t <= 0.02f) return baseArgb;

        int a = (baseArgb >>> 24) & 0xFF;
        int r0 = (baseArgb >>> 16) & 0xFF;
        int g0 = (baseArgb >>> 8) & 0xFF;
        int b0 = baseArgb & 0xFF;

        final int midR = 255, midG = 45, midB = 190;
        final int hotR = 255, hotG = 210, hotB = 72;

        float r, g, b;
        if (t < 0.65f) {
            float u = t / 0.65f;
            r = r0 + (midR - r0) * u;
            g = g0 + (midG - g0) * u;
            b = b0 + (midB - b0) * u;
        } else {
            float u = (t - 0.65f) / 0.35f;
            r = midR + (hotR - midR) * u;
            g = midG + (hotG - midG) * u;
            b = midB + (hotB - midB) * u;
        }

        int ri = clampByte(Math.round(r));
        int gi = clampByte(Math.round(g));
        int bi = clampByte(Math.round(b));
        return (a << 24) | (ri << 16) | (gi << 8) | bi;
    }

    private static float clamp01(float v) {
        if (!Float.isFinite(v)) return 0f;
        if (v < 0f) return 0f;
        if (v > 1f) return 1f;
        return v;
    }

    private static float sanitize(float v) {
        return Float.isFinite(v) ? v : 0f;
    }

    private static int clampByte(int v) {
        if (v < 0) return 0;
        if (v > 255) return 255;
        return v;
    }
}
