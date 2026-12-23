package com.bbgboard.keyboard;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.media.AudioManager;
import android.media.audiofx.Visualizer;
import androidx.core.content.ContextCompat;

/**
 * Real-Time Music-Sync RGB Visualizer engine.
 *
 * <p>Captures ultra-low-overhead FFT data from {@link Visualizer}(0) when {@code RECORD_AUDIO} is
 * granted and audio/music is actively playing. Automatically falls back to a smooth rhythmic
 * beat-pulse envelope driven by {@link AudioManager#isMusicActive()} if permission is denied or an
 * OEM device throws when attaching to audio session 0.
 *
 * <p>Strictly releases {@link Visualizer} in {@link #stop()}, {@link #setVoiceTypingPaused(boolean)},
 * and whenever music stops or the keyboard hides.
 */
public final class BkeyMusicVisualizerEngine {

    public static final int BAND_COUNT = 10;
    public static final int STYLE_SPECTRUM_COLUMNS = KeyboardPreferences.FX_MUSIC_STYLE_SPECTRUM;
    public static final int STYLE_BASS_PULSE_BORDER = KeyboardPreferences.FX_MUSIC_STYLE_BASS_PULSE;
    public static final int STYLE_FULL_KEY_WAVE = KeyboardPreferences.FX_MUSIC_STYLE_FULL_KEY_WAVE;

    private AudioManager audioManager;
    private Visualizer visualizer;
    private boolean liveFftAttached = false;
    private boolean enabled = false;
    private boolean voicePaused = false;
    private boolean musicActive = false;
    private int sensitivity = 75;

    // Written from Visualizer callback thread, read from UI thread (primitive float copies only).
    private final float[] targetBands = new float[BAND_COUNT];
    private final float[] targetBmt = new float[3]; // bass, mid, treble
    private final float[] scratchBands = new float[BAND_COUNT];
    private final float[] scratchBmt = new float[3];

    // Smoothed UI-thread state (zero allocations).
    public final float[] smoothBands = new float[BAND_COUNT];
    public float smoothBass = 0f;
    public float smoothMid = 0f;
    public float smoothTreble = 0f;

    public boolean isLiveFftActive() {
        return enabled && !voicePaused && liveFftAttached && musicActive;
    }

    public boolean isMusicActive() {
        return musicActive;
    }

    public void setSensitivity(int sensitivity) {
        this.sensitivity = Math.max(0, Math.min(100, sensitivity));
    }

    public void setVoiceTypingPaused(boolean paused, Context context) {
        if (this.voicePaused == paused) return;
        this.voicePaused = paused;
        if (paused) {
            releaseVisualizer();
        } else if (enabled && context != null) {
            start(context, true);
        }
    }

    /** Starts music-sync tracking if {@code enabled} and audio is active. Safe on any device. */
    public void start(Context context, boolean enabled) {
        this.enabled = enabled;
        if (!enabled || voicePaused || context == null) {
            releaseVisualizer();
            clearEnergies();
            musicActive = false;
            return;
        }
        try {
            if (audioManager == null) {
                audioManager = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
            }
            musicActive = audioManager != null && audioManager.isMusicActive();
        } catch (Throwable ignored) {
            musicActive = false;
        }
        if (!musicActive) {
            releaseVisualizer();
            return;
        }
        if (visualizer != null && liveFftAttached) {
            return;
        }
        try {
            boolean hasMic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO)
                    == PackageManager.PERMISSION_GRANTED;
            if (!hasMic) {
                releaseVisualizer();
                return;
            }
            releaseVisualizer();
            Visualizer v = new Visualizer(0);
            int minCapture = Visualizer.getCaptureSizeRange()[0];
            v.setCaptureSize(minCapture);
            int rate = Math.min(Visualizer.getMaxCaptureRate() / 2, 20_000);
            v.setDataCaptureListener(new Visualizer.OnDataCaptureListener() {
                @Override
                public void onWaveFormDataCapture(Visualizer vis, byte[] waveform, int samplingRate) {
                    // Unused — FFT spectrum provides cleaner bass/mid/treble separation.
                }

                @Override
                public void onFftDataCapture(Visualizer vis, byte[] fft, int samplingRate) {
                    parseFftMagnitudeBands(fft, sensitivity, targetBands, targetBmt);
                }
            }, rate, false, true);
            v.setEnabled(true);
            this.visualizer = v;
            this.liveFftAttached = true;
        } catch (Throwable ignored) {
            // OEM devices may block global audio session 0; fall back silently to Beat Mode.
            releaseVisualizer();
        }
    }

    /** Immediately stops and releases the native Visualizer object. */
    public void stop() {
        this.enabled = false;
        this.musicActive = false;
        releaseVisualizer();
        clearEnergies();
    }

    public void releaseVisualizer() {
        Visualizer v = this.visualizer;
        this.visualizer = null;
        this.liveFftAttached = false;
        if (v != null) {
            try {
                v.setEnabled(false);
            } catch (Throwable ignored) {
            }
            try {
                v.release();
            } catch (Throwable ignored) {
            }
        }
    }

    private void clearEnergies() {
        for (int i = 0; i < BAND_COUNT; i++) {
            targetBands[i] = 0f;
            smoothBands[i] = 0f;
        }
        targetBmt[0] = 0f;
        targetBmt[1] = 0f;
        targetBmt[2] = 0f;
        smoothBass = 0f;
        smoothMid = 0f;
        smoothTreble = 0f;
    }

    /**
     * Advances smoothed bands for the current frame. Returns {@code true} while audio is active
     * and the keyboard should continue animating. Zero heap allocations.
     */
    public boolean updateFrame(Context context, long nowMs) {
        if (!enabled || voicePaused) {
            releaseVisualizer();
            clearEnergies();
            return false;
        }

        boolean playing = false;
        try {
            if (audioManager == null && context != null) {
                audioManager = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
            }
            playing = audioManager != null && audioManager.isMusicActive();
        } catch (Throwable ignored) {
            playing = false;
        }

        if (!playing) {
            musicActive = false;
            releaseVisualizer();
            // Smoothly fade down to 0 when music stops.
            smoothBass = smoothStep(smoothBass, 0f);
            smoothMid = smoothStep(smoothMid, 0f);
            smoothTreble = smoothStep(smoothTreble, 0f);
            boolean anyLeft = smoothBass > 0.01f || smoothMid > 0.01f || smoothTreble > 0.01f;
            for (int i = 0; i < BAND_COUNT; i++) {
                smoothBands[i] = smoothStep(smoothBands[i], 0f);
                if (smoothBands[i] > 0.01f) anyLeft = true;
            }
            return anyLeft;
        }

        if (!musicActive) {
            musicActive = true;
            if (context != null) start(context, true);
        }

        float[] srcBands;
        float[] srcBmt;
        if (liveFftAttached) {
            srcBands = targetBands;
            srcBmt = targetBmt;
        } else {
            computeFallbackBeatFrame(nowMs / 1000f, sensitivity, scratchBands, scratchBmt);
            srcBands = scratchBands;
            srcBmt = scratchBmt;
        }

        smoothBass = smoothStep(smoothBass, srcBmt[0]);
        smoothMid = smoothStep(smoothMid, srcBmt[1]);
        smoothTreble = smoothStep(smoothTreble, srcBmt[2]);
        for (int i = 0; i < BAND_COUNT; i++) {
            smoothBands[i] = smoothStep(smoothBands[i], srcBands[i]);
        }
        return true;
    }

    /**
     * Pure FFT byte-array parser (Android signed bytes {@code -128..127}, real/imag pairs
     * starting at index 2). Never throws on null, empty, or short arrays and writes normalized
     * {@code [0.0f, 1.0f]} values into {@code outBands[0..9]} and {@code outBmt[0..2]}.
     */
    public static void parseFftMagnitudeBands(
            byte[] fftData, int sensitivity, float[] outBands, float[] outBmt) {
        if (outBands != null) {
            for (int i = 0; i < Math.min(BAND_COUNT, outBands.length); i++) {
                outBands[i] = 0f;
            }
        }
        if (outBmt != null) {
            for (int i = 0; i < Math.min(3, outBmt.length); i++) {
                outBmt[i] = 0f;
            }
        }
        if (fftData == null || fftData.length < 4 || outBands == null || outBands.length < BAND_COUNT
                || outBmt == null || outBmt.length < 3) {
            return;
        }

        float sens = Math.max(0.25f, Math.min(2.0f, sensitivity / 60f));
        int binCount = (fftData.length - 2) / 2;
        if (binCount <= 0) return;

        for (int b = 0; b < BAND_COUNT; b++) {
            int startBin = (int) Math.floor((b / (float) BAND_COUNT) * binCount);
            int endBin = Math.max(startBin + 1, (int) Math.floor(((b + 1) / (float) BAND_COUNT) * binCount));
            if (endBin > binCount) endBin = binCount;

            float sum = 0f;
            int count = 0;
            for (int bin = startBin; bin < endBin; bin++) {
                int idx = 2 + bin * 2;
                if (idx + 1 >= fftData.length) break;
                float re = fftData[idx];
                float im = fftData[idx + 1];
                float mag = (float) (Math.hypot(re, im) / 128.0);
                sum += clamp01(mag * sens);
                count++;
            }
            outBands[b] = count > 0 ? clamp01(sum / count) : 0f;
        }

        outBmt[0] = clamp01((outBands[0] + outBands[1] + outBands[2]) / 3f); // Bass
        outBmt[1] = clamp01((outBands[3] + outBands[4] + outBands[5] + outBands[6]) / 4f); // Mid
        outBmt[2] = clamp01((outBands[7] + outBands[8] + outBands[9]) / 3f); // Treble
    }

    /**
     * Pure rhythmic fallback generator used when {@code RECORD_AUDIO} is denied or
     * {@link Visualizer}(0) cannot attach on an OEM device. Always outputs {@code [0.0f, 1.0f]}.
     */
    public static void computeFallbackBeatFrame(
            float timeSec, int sensitivity, float[] outBands, float[] outBmt) {
        if (outBands == null || outBands.length < BAND_COUNT || outBmt == null || outBmt.length < 3) {
            return;
        }
        float t = Float.isFinite(timeSec) ? timeSec : 0f;
        float sens = Math.max(0.25f, Math.min(1.4f, sensitivity / 80f));

        // Smooth ~118 BPM rhythmic beat-pulse envelope
        float beatPhase = (t * (118f / 60f)) % 1f;
        if (beatPhase < 0f) beatPhase += 1f;
        float kick = (float) Math.pow(Math.max(0.0, 1.0 - beatPhase * 2.4), 2.2);
        float snarePhase = (beatPhase + 0.5f) % 1f;
        float snare = (float) Math.pow(Math.max(0.0, 1.0 - snarePhase * 3.0), 2.5);
        float hat = 0.25f + 0.25f * (float) Math.sin(t * 14.5f);

        for (int i = 0; i < BAND_COUNT; i++) {
            float pos = i / (float) (BAND_COUNT - 1);
            float wave = 0.5f + 0.5f * (float) Math.sin(t * 5.2f + i * 0.72f);
            float raw = (kick * (1f - pos * 0.75f) + snare * (0.35f + pos * 0.45f) + hat * pos * 0.35f) * 0.68f
                    + wave * 0.22f;
            outBands[i] = clamp01(raw * sens);
        }

        outBmt[0] = clamp01((outBands[0] + outBands[1] + outBands[2]) / 3f);
        outBmt[1] = clamp01((outBands[3] + outBands[4] + outBands[5] + outBands[6]) / 4f);
        outBmt[2] = clamp01((outBands[7] + outBands[8] + outBands[9]) / 3f);
    }

    private static float smoothStep(float current, float target) {
        float safeTarget = clamp01(target);
        float alpha = safeTarget > current ? 0.55f : 0.16f;
        return clamp01(current + (safeTarget - current) * alpha);
    }

    private static float clamp01(float v) {
        if (!Float.isFinite(v)) return 0f;
        if (v < 0f) return 0f;
        if (v > 1f) return 1f;
        return v;
    }
}
