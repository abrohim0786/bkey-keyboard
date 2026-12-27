package com.bbgboard.keyboard;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.SoundPool;
import android.os.SystemClock;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

public class SoundController {

    /**
     * The sounds are made at the phone's own output rate, so Android plays them on its fast,
     * low-latency path without resampling (Android's audio latency guidance). 44100 until known.
     */
    private static volatile int SAMPLE_RATE = 44100;
    private final Context context;
    private final KeyboardPreferences prefs;
    private final AudioManager audioManager;
    private volatile SoundPool soundPool;
    private int poolGeneration = 0;
    private final ThreadLocal<SoundPool> loadingPool = new ThreadLocal<>();
    private final ThreadLocal<Integer> loadingGen = new ThreadLocal<>();

    private final int[] tapSoundIds = new int[17];
    private final int[] swipeSoundIds = new int[17];
    private int backspaceSoundId = 0;
    private int typewriterDingSoundId = 0;
    private final java.util.Random pitchRng = new java.util.Random();

    public SoundController(Context context, KeyboardPreferences prefs) {
        this.context = context.getApplicationContext();
        this.prefs = prefs;
        this.audioManager = (AudioManager) this.context.getSystemService(Context.AUDIO_SERVICE);
        SAMPLE_RATE = outputSampleRate(audioManager);
        ensureLoaded();
    }

    /** The phone's native output sample rate, or 44100 when it does not say. */
    private static int outputSampleRate(AudioManager am) {
        try {
            String r = am == null ? null : am.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE);
            int rate = r == null ? 0 : Integer.parseInt(r.trim());
            if (rate >= 8000 && rate <= 192000) return rate;
        } catch (Exception ignored) {
        }
        return 44100;
    }

    /** Settings previews: load the sounds even while they are off or on the system tone, so a tapped tone plays. */
    public synchronized void loadForPreview() {
        if (soundPool == null) initSoundPool();
    }

    public synchronized void ensureLoaded() {
        if (soundPool != null) return;
        boolean needed = (prefs.isSoundEnabled() && prefs.getSoundProfile() != KeyboardPreferences.SOUND_PROFILE_SYSTEM)
                || (prefs.isSwipeSoundEnabled() && prefs.getSwipeSoundProfile() != KeyboardPreferences.SWIPE_SOUND_SILENT);
        if (!needed) return;
        initSoundPool();
    }

    private void initSoundPool() {
        final SoundPool pool;
        final int gen;
        try {
            AudioAttributes attrs = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build();

            pool = new SoundPool.Builder()
                    .setMaxStreams(12)
                    .setAudioAttributes(attrs)
                    .build();
            soundPool = pool;
            gen = ++poolGeneration;
        } catch (Exception e) {
            AppLogger.log("SoundController", "initSoundPool()", e);
            return;
        }

        Thread t = new Thread(() -> loadOrBuildSounds(pool, gen), "SoundController-load");
        t.setUncaughtExceptionHandler(AppLogger.BACKGROUND_HANDLER);
        t.start();
    }

    public void release() {
        releaseSounds();
    }

    public synchronized void releaseSounds() {
        poolGeneration++;
        SoundPool old = soundPool;
        soundPool = null;
        java.util.Arrays.fill(tapSoundIds, 0);
        java.util.Arrays.fill(swipeSoundIds, 0);
        backspaceSoundId = 0;
        typewriterDingSoundId = 0;
        try {
            if (old != null) old.release();
        } catch (Exception e) {
            AppLogger.log("SoundController", "releaseSounds()", e);
        }
    }

    private synchronized boolean isPoolActive(SoundPool pool, int gen) {
        return pool != null && pool == soundPool && gen == poolGeneration;
    }

    private synchronized int safeLoadRes(SoundPool pool, int gen, int resId) {
        if (!isPoolActive(pool, gen)) return 0;
        try {
            return pool.load(context, resId, 1);
        } catch (Exception e) {
            AppLogger.log("SoundController", "safeLoadRes()", e);
            return 0;
        }
    }

    private synchronized int safeLoadPath(SoundPool pool, int gen, String path) {
        if (!isPoolActive(pool, gen)) return 0;
        try {
            return pool.load(path, 1);
        } catch (Exception e) {
            AppLogger.log("SoundController", "safeLoadPath()", e);
            return 0;
        }
    }

    private synchronized void setTapId(SoundPool pool, int gen, int idx, int id) {
        if (isPoolActive(pool, gen)) tapSoundIds[idx] = id;
    }

    private synchronized void setSwipeId(SoundPool pool, int gen, int idx, int id) {
        if (isPoolActive(pool, gen)) swipeSoundIds[idx] = id;
    }

    private synchronized void setBackspaceId(SoundPool pool, int gen, int id) {
        if (isPoolActive(pool, gen)) backspaceSoundId = id;
    }

    private synchronized void setDingId(SoundPool pool, int gen, int id) {
        if (isPoolActive(pool, gen)) typewriterDingSoundId = id;
    }

    private void loadOrBuildSounds(final SoundPool pool, final int gen) {
        if (!isPoolActive(pool, gen)) return;
        loadingPool.set(pool);
        loadingGen.set(gen);
        try {
            // A recorded clicky switch press (CC0, see THIRD_PARTY_NOTICES.md), shipped as is.
            setTapId(pool, gen, KeyboardPreferences.SOUND_PROFILE_CLICKY, safeLoadRes(pool, gen, R.raw.tap_clicky));
            // A deeper clicky press with its key-up (CC0, see THIRD_PARTY_NOTICES.md), shipped as is.
            setTapId(pool, gen, KeyboardPreferences.SOUND_PROFILE_CLICKY_DEEP, safeLoadRes(pool, gen, R.raw.tap_clicky_deep));
            if (!isPoolActive(pool, gen)) return;
            File cacheDir = new File(context.getCacheDir(), "bb_sounds_v15_" + SAMPLE_RATE);
            if (!cacheDir.exists()) {
                cacheDir.mkdirs();
            }
            // Sounds drawn by earlier versions (or for another sample rate) are never read again.
            File[] old = context.getCacheDir().listFiles((d, name) -> name.startsWith("bb_sounds_") && !name.equals(cacheDir.getName()));
            if (old != null) for (File dir : old) deleteTree(dir);

            final int[] ids = {0, 1, 2, 3, 4, 6, 7, 8, 9, 10,
                    KeyboardPreferences.SOUND_PROFILE_CREAMY_THOCK,
                    KeyboardPreferences.SOUND_PROFILE_BLUE_CLICKY,
                    KeyboardPreferences.SOUND_PROFILE_SILENT_TACTILE,
                    KeyboardPreferences.SOUND_PROFILE_TYPEWRITER};
            final String[] tapNames = {"tap_bb_classic.wav", "tap_bb_q10.wav", "tap_gboard_pop.wav", "tap_mech_switch.wav",
                    "tap_ios_tick.wav", "tap_typewriter.wav", "tap_wooden.wav", "tap_waterdrop.wav", "tap_glass.wav", "tap_bb_original.wav",
                    "tap_creamy_thock.wav", "tap_blue_clicky.wav", "tap_silent_tactile.wav", "tap_mech_typewriter.wav"};
            final int[] swipeIds = {0, 1, 2, 3, 4, 6, 7, 8, 9, 10};
            final String[] swNames = {"sw_air_flick.wav", "sw_velvet.wav", "sw_double_pulse.wav", "sw_harmonic.wav",
                    "sw_whoosh.wav", "sw_glass_ping.wav", "sw_paper.wav", "sw_bubble.wav", "sw_triple_tick.wav", "sw_bb_original.wav"};
            final String bsName = "tap_backspace_soft.wav";
            final String dingName = "tap_typewriter_ding.wav";

            boolean allCached = new File(cacheDir, bsName).exists() && new File(cacheDir, dingName).exists();
            for (String n : tapNames) allCached &= new File(cacheDir, n).exists();
            for (String n : swNames) allCached &= new File(cacheDir, n).exists();
            if (allCached) {
                for (int i = 0; i < ids.length; i++) {
                    if (!isPoolActive(pool, gen)) return;
                    setTapId(pool, gen, ids[i], safeLoadPath(pool, gen, new File(cacheDir, tapNames[i]).getAbsolutePath()));
                }
                for (int i = 0; i < swipeIds.length; i++) {
                    if (!isPoolActive(pool, gen)) return;
                    setSwipeId(pool, gen, swipeIds[i], safeLoadPath(pool, gen, new File(cacheDir, swNames[i]).getAbsolutePath()));
                }
                setBackspaceId(pool, gen, safeLoadPath(pool, gen, new File(cacheDir, bsName).getAbsolutePath()));
                setDingId(pool, gen, safeLoadPath(pool, gen, new File(cacheDir, dingName).getAbsolutePath()));
                return;
            }

            setTapId(pool, gen, 0, buildBlackBerryClassicTapWav(cacheDir, tapNames[0]));
            setTapId(pool, gen, 1, buildBlackBerryQ10DeepWav(cacheDir, tapNames[1]));
            setTapId(pool, gen, 2, buildGboardRisingPopWav(cacheDir, tapNames[2]));
            setTapId(pool, gen, 3, buildMechanicalDoubleClickWav(cacheDir, tapNames[3]));
            setTapId(pool, gen, 4, buildIosCrispTickWav(cacheDir, tapNames[4]));
            setTapId(pool, gen, 6, buildTypewriterTapWav(cacheDir, tapNames[5]));
            setTapId(pool, gen, 7, buildWoodenTapWav(cacheDir, tapNames[6]));
            setTapId(pool, gen, 8, buildWaterDropTapWav(cacheDir, tapNames[7]));
            setTapId(pool, gen, 9, buildSoftGlassTapWav(cacheDir, tapNames[8]));
            setTapId(pool, gen, 10, buildBlackBerryOriginalTapWav(cacheDir, tapNames[9]));
            setTapId(pool, gen, KeyboardPreferences.SOUND_PROFILE_CREAMY_THOCK, buildCreamyThockTapWav(cacheDir, tapNames[10]));
            setTapId(pool, gen, KeyboardPreferences.SOUND_PROFILE_BLUE_CLICKY, buildBlueClickyTapWav(cacheDir, tapNames[11]));
            setTapId(pool, gen, KeyboardPreferences.SOUND_PROFILE_SILENT_TACTILE, buildSilentTactileTapWav(cacheDir, tapNames[12]));
            setTapId(pool, gen, KeyboardPreferences.SOUND_PROFILE_TYPEWRITER, buildMechanicalTypewriterTapWav(cacheDir, tapNames[13]));

            setBackspaceId(pool, gen, buildSoftBackspaceWav(cacheDir, bsName));
            setDingId(pool, gen, buildTypewriterCarriageDingWav(cacheDir, dingName));

            setSwipeId(pool, gen, 0, buildSwipeAirFlickWav(cacheDir, swNames[0]));
            setSwipeId(pool, gen, 1, buildSwipeVelvetShimmerWav(cacheDir, swNames[1]));
            setSwipeId(pool, gen, 2, buildSwipeDoublePulseWav(cacheDir, swNames[2]));
            setSwipeId(pool, gen, 3, buildSwipeHarmonicGlideWav(cacheDir, swNames[3]));
            setSwipeId(pool, gen, 4, buildSwipeWarmWhooshWav(cacheDir, swNames[4]));
            setSwipeId(pool, gen, 6, buildSwipeGlassPingWav(cacheDir, swNames[5]));
            setSwipeId(pool, gen, 7, buildSwipePaperSwishWav(cacheDir, swNames[6]));
            setSwipeId(pool, gen, 8, buildSwipeBubbleRiseWav(cacheDir, swNames[7]));
            setSwipeId(pool, gen, 9, buildSwipeTripleTickWav(cacheDir, swNames[8]));
            setSwipeId(pool, gen, 10, buildSwipeBlackBerryOriginalWav(cacheDir, swNames[9]));

        } catch (Exception e) {
            AppLogger.log("SoundController", "loadOrBuildSounds()", e);
        } finally {
            loadingPool.remove();
            loadingGen.remove();
        }
    }

    private static class Bandpass {
        private double low = 0.0, band = 0.0;
        private final double q;
        Bandpass(double q) { this.q = q; }
        double process(double in, double fc) {
            double f = 2.0 * Math.sin(Math.PI * Math.min(fc, SAMPLE_RATE * 0.45) / SAMPLE_RATE);
            low += f * band;
            double high = in - low - q * band;
            band += f * high;
            return band;
        }
    }

    private static class Lowpass {
        private double low = 0.0, band = 0.0;
        private final double q;
        Lowpass(double q) { this.q = q; }
        double process(double in, double fc) {
            double f = 2.0 * Math.sin(Math.PI * Math.min(fc, SAMPLE_RATE * 0.45) / SAMPLE_RATE);
            low += f * band;
            double high = in - low - q * band;
            band += f * high;
            return low;
        }
    }

    private static void addResonance(double[] buf, int startSample, double freq, double freqEnd,
                                     double decayMs, double amp, double attackMs) {
        int n = buf.length - startSample;
        double ph = 0.0;
        double tau = decayMs / 1000.0 * SAMPLE_RATE;
        double atk = Math.max(1.0, attackMs / 1000.0 * SAMPLE_RATE);
        for (int i = 0; i < n; i++) {
            double p = (double) i / Math.max(1, n);
            double fr = freq + (freqEnd - freq) * Math.min(1.0, p * 3.0);
            ph += 2.0 * Math.PI * fr / SAMPLE_RATE;
            double env = Math.exp(-i / tau) * Math.min(1.0, i / atk);
            buf[startSample + i] += Math.sin(ph) * env * amp;
        }
    }

    private static void addNoiseBurst(double[] buf, int startSample, double centerHz, double q,
                                      double decayMs, double amp, long seed) {
        java.util.Random rnd = new java.util.Random(seed);
        Bandpass bp = new Bandpass(q);
        double tau = decayMs / 1000.0 * SAMPLE_RATE;
        int n = buf.length - startSample;
        for (int i = 0; i < n; i++) {
            double noise = rnd.nextDouble() * 2.0 - 1.0;
            double env = Math.exp(-i / tau);
            buf[startSample + i] += bp.process(noise, centerHz) * env * amp;
        }
    }

    private int finishSound(File dir, String name, double[] buf, double peak) {
        return finishSound(dir, name, buf, peak, Math.min(buf.length / 8, ms(3)));
    }

    private int finishSound(File dir, String name, double[] buf, double peak, int fade) {
        try {
            double max = 1e-9;
            for (double v : buf) max = Math.max(max, Math.abs(v));
            short[] pcm = new short[buf.length];
            for (int i = 0; i < buf.length; i++) {
                double v = buf[i] / max * peak;
                if (i >= buf.length - fade) v *= (double) (buf.length - i) / fade;
                pcm[i] = (short) (Math.max(-1.0, Math.min(1.0, v)) * 32000);
            }
            File f = new File(dir, name);
            writeWavFile(f, pcm, SAMPLE_RATE);
            SoundPool pool = loadingPool.get();
            Integer gen = loadingGen.get();
            if (pool == null || gen == null) return 0;
            return safeLoadPath(pool, gen, f.getAbsolutePath());
        } catch (Exception e) { return 0; }
    }

    private static int ms(int millis) { return (SAMPLE_RATE * millis) / 1000; }

    // Letter taps end in a 5 ms fade so fast typing stays crisp without a cut-off click.
    private static final int TAP_FADE_MS = 5;

    private int buildBlackBerryClassicTapWav(File dir, String name) {
        double[] b = new double[ms(15)];
        addNoiseBurst(b, 0, 3200.0, 1.6, 2.2, 0.9, 11);
        addResonance(b, 0, 1250.0, 900.0, 2.5, 0.55, 0.15);
        addResonance(b, ms(1), 240.0, 180.0, 4.0, 0.85, 0.5);
        return finishSound(dir, name, b, 0.80, ms(TAP_FADE_MS));
    }

    private int buildBlackBerryOriginalTapWav(File dir, String name) {
        double[] b = new double[ms(9)];
        addResonance(b, 0, 115.0, 95.0, 3.5, 1.0, 0.3);
        addResonance(b, 0, 205.0, 170.0, 2.5, 0.75, 0.3);
        addResonance(b, ms(3), 170.0, 130.0, 2.8, 0.45, 0.3);
        addNoiseBurst(b, 0, 520.0, 1.1, 2.2, 0.32, 101);
        addNoiseBurst(b, 0, 1500.0, 1.2, 1.2, 0.10, 103);
        return finishSound(dir, name, b, 0.78, ms(TAP_FADE_MS));
    }

    private int buildBlackBerryQ10DeepWav(File dir, String name) {
        double[] b = new double[ms(15)];
        addNoiseBurst(b, 0, 700.0, 1.2, 2.5, 0.45, 23);
        addResonance(b, 0, 165.0, 120.0, 4.5, 1.0, 0.8);
        addResonance(b, 0, 330.0, 240.0, 3.0, 0.35, 0.8);
        return finishSound(dir, name, b, 0.85, ms(TAP_FADE_MS));
    }

    private int buildGboardRisingPopWav(File dir, String name) {
        double[] b = new double[ms(15)];
        addResonance(b, 0, 1150.0, 480.0, 4.0, 1.0, 0.35);
        addResonance(b, 0, 2300.0, 960.0, 2.5, 0.18, 0.3);
        addNoiseBurst(b, 0, 1800.0, 1.0, 1.5, 0.12, 31);
        return finishSound(dir, name, b, 0.72, ms(TAP_FADE_MS));
    }

    private int buildMechanicalDoubleClickWav(File dir, String name) {
        double[] b = new double[ms(15)];
        addNoiseBurst(b, 0, 4200.0, 2.2, 1.6, 0.9, 41);
        addResonance(b, 0, 2600.0, 2200.0, 2.0, 0.35, 0.1);
        int s2 = ms(5);
        addNoiseBurst(b, s2, 1700.0, 1.4, 1.8, 0.95, 42);
        addResonance(b, s2, 420.0, 300.0, 3.0, 0.9, 0.4);
        return finishSound(dir, name, b, 0.85, ms(TAP_FADE_MS));
    }

    private int buildIosCrispTickWav(File dir, String name) {
        double[] b = new double[ms(12)];
        addResonance(b, 0, 2800.0, 2300.0, 2.6, 1.0, 0.08);
        addResonance(b, 0, 4300.0, 3600.0, 1.6, 0.4, 0.08);
        addNoiseBurst(b, 0, 5200.0, 1.5, 1.0, 0.25, 51);
        return finishSound(dir, name, b, 0.70, ms(TAP_FADE_MS));
    }

    private int buildSoftBackspaceWav(File dir, String name) {
        double[] b = new double[ms(20)];
        addNoiseBurst(b, 0, 900.0, 1.2, 2.0, 0.4, 61);
        addResonance(b, 0, 205.0, 135.0, 6.0, 1.0, 0.6);
        return finishSound(dir, name, b, 0.70);
    }

    /** Profile 11: Creamy Thock (deep damped PBT keycap thock). */
    private int buildCreamyThockTapWav(File dir, String name) {
        double[] b = new double[ms(48)];
        addResonance(b, 0, 138.0, 88.0, 15.0, 1.0, 0.5);
        addResonance(b, ms(1), 275.0, 185.0, 9.5, 0.55, 0.4);
        addNoiseBurst(b, 0, 520.0, 1.25, 2.8, 0.42, 211);
        return finishSound(dir, name, b, 0.86);
    }

    /** Profile 12: Blue Clicky (crisp click-jacket transient + bottom-out). */
    private int buildBlueClickyTapWav(File dir, String name) {
        double[] b = new double[ms(52)];
        addNoiseBurst(b, 0, 4800.0, 2.4, 1.4, 1.0, 221);
        addResonance(b, 0, 2950.0, 2400.0, 2.6, 0.48, 0.08);
        int s2 = ms(7);
        addNoiseBurst(b, s2, 1650.0, 1.5, 2.4, 0.78, 222);
        addResonance(b, s2, 390.0, 270.0, 11.0, 0.75, 0.35);
        return finishSound(dir, name, b, 0.84);
    }

    /** Profile 13: Silent Tactile (soft silicone-dampened muted bump). */
    private int buildSilentTactileTapWav(File dir, String name) {
        double[] b = new double[ms(30)];
        addResonance(b, 0, 215.0, 145.0, 8.5, 0.9, 0.6);
        addNoiseBurst(b, 0, 640.0, 1.1, 2.0, 0.25, 231);
        return finishSound(dir, name, b, 0.48);
    }

    /** Profile 14: Mechanical Typewriter strike (metallic lever clack + platen body). */
    private int buildMechanicalTypewriterTapWav(File dir, String name) {
        double[] b = new double[ms(62)];
        addNoiseBurst(b, 0, 2850.0, 1.2, 2.6, 0.95, 241);
        addResonance(b, 0, 2080.0, 1820.0, 8.0, 0.82, 0.08);
        addResonance(b, 0, 3920.0, 3550.0, 5.5, 0.42, 0.08);
        addResonance(b, ms(2), 145.0, 105.0, 15.0, 0.88, 0.4);
        return finishSound(dir, name, b, 0.85);
    }

    /** Carriage return bell ding played on Enter when Mechanical Typewriter profile is selected. */
    private int buildTypewriterCarriageDingWav(File dir, String name) {
        double[] b = new double[ms(210)];
        addNoiseBurst(b, 0, 3200.0, 1.4, 2.0, 0.30, 249);
        addResonance(b, 0, 2240.0, 2235.0, 72.0, 1.0, 0.2);
        addResonance(b, 0, 4480.0, 4470.0, 40.0, 0.36, 0.2);
        return finishSound(dir, name, b, 0.78);
    }

    private int buildSwipeBlackBerryOriginalWav(File dir, String name) {
        int n = ms(122);
        double[] b = new double[n];
        java.util.Random rnd = new java.util.Random(131);
        Bandpass bp = new Bandpass(0.8);
        for (int i = 0; i < n; i++) {
            double t = i * 1000.0 / SAMPLE_RATE;
            double fc = 1500.0 + 2500.0 * Math.exp(-t / 28.0);
            double attack = t < 24.0 ? Math.pow(t / 24.0, 1.3) : 1.0;
            double decay = t < 24.0 ? 1.0 : Math.exp(-(t - 24.0) / 20.0);
            double tail = 0.10 * Math.exp(-Math.pow((t - 104.0) / 7.0, 2.0));
            b[i] = bp.process(rnd.nextDouble() * 2.0 - 1.0, fc) * (attack * decay + tail);
        }
        addResonance(b, 0, 190.0, 150.0, 30.0, 0.25, 4.0);
        return finishSound(dir, name, b, 0.80);
    }

    private int buildSwipeAirFlickWav(File dir, String name) {
        int n = ms(150);
        double[] b = new double[n];
        java.util.Random rnd = new java.util.Random(71);
        Bandpass bp = new Bandpass(0.9);
        for (int i = 0; i < n; i++) {
            double p = (double) i / n;
            double fc = 700.0 + 3600.0 * Math.pow(p, 1.4);
            double env = Math.pow(Math.sin(Math.PI * Math.pow(p, 0.65)), 1.5);
            b[i] = bp.process(rnd.nextDouble() * 2.0 - 1.0, fc) * env;
        }
        addResonance(b, 0, 900.0, 1900.0, 70.0, 0.20, 6.0);
        return finishSound(dir, name, b, 0.85);
    }

    private int buildSwipeVelvetShimmerWav(File dir, String name) {
        int n = ms(170);
        double[] b = new double[n];
        java.util.Random rnd = new java.util.Random(72);
        Lowpass lp = new Lowpass(1.1);
        double ph = 0.0;
        for (int i = 0; i < n; i++) {
            double p = (double) i / n;
            double fc = 450.0 + 1500.0 * p;
            double env = Math.sin(Math.PI * p);
            env *= env;
            double noise = lp.process(rnd.nextDouble() * 2.0 - 1.0, fc) * env;
            ph += 2.0 * Math.PI * (480.0 + 380.0 * p) / SAMPLE_RATE;
            b[i] = noise * 0.9 + Math.sin(ph) * env * 0.35;
        }
        return finishSound(dir, name, b, 0.82);
    }

    private int buildSwipeDoublePulseWav(File dir, String name) {
        double[] b = new double[ms(130)];
        addNoiseBurst(b, 0, 1400.0, 1.4, 2.5, 0.8, 81);
        addResonance(b, 0, 520.0, 400.0, 14.0, 1.0, 0.4);
        int s2 = ms(62);
        addNoiseBurst(b, s2, 2400.0, 1.6, 2.0, 0.7, 82);
        addResonance(b, s2, 820.0, 660.0, 16.0, 1.0, 0.4);
        return finishSound(dir, name, b, 0.85);
    }

    private int buildSwipeHarmonicGlideWav(File dir, String name) {
        int n = ms(190);
        double[] b = new double[n];
        double ph1 = 0.0, ph2 = 0.0;
        for (int i = 0; i < n; i++) {
            double p = (double) i / n;
            double f1 = 660.0 + 900.0 * Math.min(1.0, p * 1.8);
            ph1 += 2.0 * Math.PI * f1 / SAMPLE_RATE;
            ph2 += 2.0 * Math.PI * f1 * 2.01 / SAMPLE_RATE;
            double env = Math.min(1.0, i / 90.0) * Math.exp(-p * 4.2);
            b[i] = (Math.sin(ph1) * 0.8 + Math.sin(ph2) * 0.25) * env;
        }
        addNoiseBurst(b, 0, 3000.0, 1.0, 10.0, 0.10, 91);
        return finishSound(dir, name, b, 0.78);
    }

    private int buildSwipeWarmWhooshWav(File dir, String name) {
        int n = ms(210);
        double[] b = new double[n];
        java.util.Random rnd = new java.util.Random(92);
        Bandpass bp = new Bandpass(1.3);
        for (int i = 0; i < n; i++) {
            double p = (double) i / n;
            double fc = 420.0 + 1500.0 * Math.sin(Math.PI * p);
            double env = Math.pow(Math.sin(Math.PI * p), 1.3);
            b[i] = bp.process(rnd.nextDouble() * 2.0 - 1.0, fc) * env;
        }
        addResonance(b, 0, 300.0, 420.0, 120.0, 0.15, 25.0);
        return finishSound(dir, name, b, 0.85);
    }

    private int buildTypewriterTapWav(File dir, String name) {
        double[] b = new double[ms(15)];
        addNoiseBurst(b, 0, 2600.0, 1.0, 2.0, 0.9, 101);
        addResonance(b, 0, 1750.0, 1500.0, 3.0, 0.8, 0.1);
        addResonance(b, 0, 3400.0, 3000.0, 2.0, 0.35, 0.1);
        addResonance(b, ms(2), 150.0, 110.0, 4.0, 0.9, 0.4);
        return finishSound(dir, name, b, 0.82, ms(TAP_FADE_MS));
    }

    private int buildWoodenTapWav(File dir, String name) {
        double[] b = new double[ms(15)];
        addNoiseBurst(b, 0, 1300.0, 1.4, 1.8, 0.4, 111);
        addResonance(b, 0, 540.0, 420.0, 4.0, 1.0, 0.3);
        addResonance(b, 0, 1130.0, 900.0, 2.5, 0.30, 0.3);
        return finishSound(dir, name, b, 0.80, ms(TAP_FADE_MS));
    }

    private int buildWaterDropTapWav(File dir, String name) {
        int n = ms(15);
        double[] b = new double[n];
        double ph = 0.0;
        for (int i = 0; i < n; i++) {
            double p = (double) i / n;
            double freq = 520.0 + 1000.0 * (1.0 - Math.exp(-p * 9.0));
            ph += 2.0 * Math.PI * freq / SAMPLE_RATE;
            double env = Math.min(1.0, i / 30.0) * Math.exp(-p * 7.0);
            b[i] = Math.sin(ph) * env;
        }
        return finishSound(dir, name, b, 0.72, ms(TAP_FADE_MS));
    }

    private int buildSoftGlassTapWav(File dir, String name) {
        double[] b = new double[ms(15)];
        addResonance(b, 0, 1760.0, 1760.0, 4.0, 1.0, 0.8);
        addResonance(b, 0, 2637.0, 2637.0, 2.5, 0.45, 0.8);
        addResonance(b, 0, 3520.0, 3520.0, 1.5, 0.15, 0.8);
        return finishSound(dir, name, b, 0.62, ms(TAP_FADE_MS));
    }

    private int buildSwipeGlassPingWav(File dir, String name) {
        double[] b = new double[ms(260)];
        addResonance(b, 0, 1319.0, 1319.0, 70.0, 0.85, 1.0);
        addResonance(b, 0, 2638.0, 2638.0, 35.0, 0.25, 1.0);
        addResonance(b, ms(55), 1760.0, 1760.0, 90.0, 1.0, 1.0);
        addResonance(b, ms(55), 3520.0, 3520.0, 40.0, 0.25, 1.0);
        return finishSound(dir, name, b, 0.72);
    }

    private int buildSwipePaperSwishWav(File dir, String name) {
        int n = ms(110);
        double[] b = new double[n];
        java.util.Random rnd = new java.util.Random(121);
        Bandpass bp = new Bandpass(0.7);
        for (int i = 0; i < n; i++) {
            double p = (double) i / n;
            double fc = 1800.0 + 4200.0 * p;
            double env = Math.pow(Math.sin(Math.PI * Math.pow(p, 0.8)), 2.0);
            b[i] = bp.process(rnd.nextDouble() * 2.0 - 1.0, fc) * env;
        }
        return finishSound(dir, name, b, 0.80);
    }

    private int buildSwipeBubbleRiseWav(File dir, String name) {
        int n = ms(150);
        double[] b = new double[n];
        double ph = 0.0;
        for (int i = 0; i < n; i++) {
            double p = (double) i / n;
            double freq = 380.0 + 820.0 * Math.pow(p, 0.8) + 25.0 * Math.sin(2.0 * Math.PI * 22.0 * p);
            ph += 2.0 * Math.PI * freq / SAMPLE_RATE;
            double env = Math.min(1.0, i / 120.0) * Math.exp(-Math.pow(p, 1.5) * 4.5);
            b[i] = Math.sin(ph) * env;
        }
        return finishSound(dir, name, b, 0.78);
    }

    private int buildSwipeTripleTickWav(File dir, String name) {
        double[] b = new double[ms(120)];
        addResonance(b, 0, 1800.0, 1500.0, 5.0, 0.9, 0.1);
        addNoiseBurst(b, 0, 3500.0, 1.4, 1.5, 0.4, 131);
        addResonance(b, ms(32), 2200.0, 1900.0, 5.0, 0.95, 0.1);
        addNoiseBurst(b, ms(32), 4000.0, 1.4, 1.5, 0.4, 132);
        addResonance(b, ms(64), 2800.0, 2400.0, 6.0, 1.0, 0.1);
        addNoiseBurst(b, ms(64), 4500.0, 1.4, 1.5, 0.4, 133);
        return finishSound(dir, name, b, 0.80);
    }

    private void writeWavFile(File file, short[] pcmData, int sampleRate) throws Exception {
        int byteRate = sampleRate * 2;
        int dataSize = pcmData.length * 2;
        ByteBuffer buffer = ByteBuffer.allocate(44 + dataSize);
        buffer.order(ByteOrder.LITTLE_ENDIAN);

        buffer.put("RIFF".getBytes("US-ASCII"));
        buffer.putInt(36 + dataSize);
        buffer.put("WAVE".getBytes("US-ASCII"));
        buffer.put("fmt ".getBytes("US-ASCII"));
        buffer.putInt(16);
        buffer.putShort((short) 1);
        buffer.putShort((short) 1);
        buffer.putInt(sampleRate);
        buffer.putInt(byteRate);
        buffer.putShort((short) 2);
        buffer.putShort((short) 16);
        buffer.put("data".getBytes("US-ASCII"));
        buffer.putInt(dataSize);

        for (short s : pcmData) {
            buffer.putShort(s);
        }

        FileOutputStream fos = new FileOutputStream(file);
        try {
            fos.write(buffer.array());
        } finally {
            fos.close();
        }
    }

    // Two fingers landing together would start the same click twice at once, which sounds
    // louder and different. A second click within this window is skipped; normal typing is far slower.
    private static final long KEY_CLICK_MIN_GAP_MS = 25L;
    // A click that starts while the previous one is still ringing (two fingers a few ms apart)
    // is played a little quieter so the two together are not louder than one. Normal typing,
    // even fast, is slower than this, so it is never touched.
    private static final long KEY_CLICK_OVERLAP_MS = 45L;
    private static final float KEY_CLICK_OVERLAP_GAIN = 0.65f;
    private long lastKeyClickUptime = 0L;

    private float nextJitterRate(float baseRate) {
        // Subtle +/- 4% organic pitch variation per keystroke so rapid typing never sounds robotic.
        float factor = 0.96f + pitchRng.nextFloat() * 0.08f;
        return Math.max(0.5f, Math.min(2.0f, baseRate * factor));
    }

    public void playKeyClick() {
        if (!prefs.isSoundEnabled()) return;
        float vol = prefs.getSoundVolume() / 100f;
        if (vol <= 0.01f) return;

        int profile = prefs.getSoundProfile();
        if (profile == KeyboardPreferences.SOUND_PROFILE_SYSTEM) {
            if (audioManager != null) {
                // Like LatinIME: Android's keyboard key sound, at the slider's volume once set
                // (-1: Android's own key-click volume until then).
                audioManager.playSoundEffect(AudioManager.FX_KEYPRESS_STANDARD, prefs.hasCustomSoundVolume() ? vol : -1f);
            }
            return;
        }

        int idx = Math.max(0, Math.min(tapSoundIds.length - 1, profile));
        int soundId = tapSoundIds[idx];
        SoundPool pool = soundPool;
        if (pool != null && soundId != 0) {
            try {
                pool.play(soundId, vol * 0.85f, vol * 0.85f, 1, 0, nextJitterRate(1.0f));
            } catch (Exception ignored) {}
        }
    }

    /** Plays the Enter key click, including the typewriter carriage-return bell ding when active. */
    public void playEnterKeyClick() {
        if (!prefs.isSoundEnabled()) return;
        int profile = prefs.getSoundProfile();
        if (profile == KeyboardPreferences.SOUND_PROFILE_TYPEWRITER) {
            long now = SystemClock.uptimeMillis();
            long gap = now - lastKeyClickUptime;
            if (gap < KEY_CLICK_MIN_GAP_MS) return;
            lastKeyClickUptime = now;
            float vol = prefs.getSoundVolume() / 100f;
            if (vol <= 0.01f) return;
            SoundPool pool = soundPool;
            if (pool != null && typewriterDingSoundId != 0) {
                try {
                    pool.play(typewriterDingSoundId, vol * 0.82f, vol * 0.82f, 1, 0, nextJitterRate(1.0f));
                    return;
                } catch (Exception ignored) {}
            }
        }
        playKeyClick();
    }

    /** Backspace press: same overlap rule as a normal key, so a delete plus another key at once is not louder. */
    public void playBackspaceClick() {
        playBackspaceClick(0.95f);
    }

    /** rate: playback pitch/speed (0.95 normal); held-delete repeat raises it as it speeds up. */
    public void playBackspaceClick(float rate) {
        if (!prefs.isSoundEnabled()) return;
        float vol = (prefs.getSoundVolume() / 100f) * 0.45f;
        if (vol <= 0.01f) return;

        int profile = prefs.getSoundProfile();
        if (profile == KeyboardPreferences.SOUND_PROFILE_SYSTEM) {
            if (audioManager != null) {
                audioManager.playSoundEffect(AudioManager.FX_KEYPRESS_DELETE, prefs.hasCustomSoundVolume() ? prefs.getSoundVolume() / 100f : -1f);
            }
            return;
        }

        SoundPool pool = soundPool;
        if (pool != null && backspaceSoundId != 0) {
            try {
                pool.play(backspaceSoundId, vol, vol, 1, 0, nextJitterRate(rate));
            } catch (Exception ignored) {}
        }
    }

    /** Shared haptic engine used by both the keyboard view and Haptic Studio preview pad. */
    public static boolean triggerHaptic(Context ctx, KeyboardPreferences prefs, boolean longPress) {
        if (ctx == null || prefs == null || !prefs.isVibrationEnabled()) return false;
        int ms = prefs.getVibrationMs();
        int intensityPct = prefs.getHapticIntensity();
        float intensityNorm = Math.max(0.10f, Math.min(1.0f, intensityPct / 100f));
        try {
            android.os.Vibrator vib = (android.os.Vibrator) ctx.getSystemService(Context.VIBRATOR_SERVICE);
            if (vib != null && vib.hasVibrator() && ms > 0) {
                int d = longPress ? Math.min(60, ms * 3 / 2) : ms;
                if (android.os.Build.VERSION.SDK_INT >= 30
                        && vib.areAllPrimitivesSupported(android.os.VibrationEffect.Composition.PRIMITIVE_CLICK)) {
                    float durNorm = Math.max(0.25f, Math.min(1.0f, d / 30f));
                    float scale = longPress ? 1.0f : Math.max(0.15f, Math.min(1.0f, (durNorm * 0.45f) + (intensityNorm * 0.55f)));
                    vib.vibrate(android.os.VibrationEffect.startComposition()
                            .addPrimitive(android.os.VibrationEffect.Composition.PRIMITIVE_CLICK, scale)
                            .compose());
                    return true;
                }
                if (android.os.Build.VERSION.SDK_INT >= 26) {
                    int amp = Math.max(1, Math.min(255, Math.round(intensityNorm * 255f)));
                    vib.vibrate(android.os.VibrationEffect.createOneShot(d, amp));
                } else {
                    vib.vibrate(d);
                }
                return true;
            }
        } catch (Exception ignored) {}
        return false;
    }

    private float swipeGain() {
        float x = prefs.getSwipeSoundVolume() / 100f;
        return (float) (0.6 * Math.pow(x, 3.0));
    }

    public void playSwipeUpSound() {
        if (!prefs.isSwipeSoundEnabled()) return;
        int swipeProfile = prefs.getSwipeSoundProfile();
        if (swipeProfile == KeyboardPreferences.SWIPE_SOUND_SILENT) return;

        float vol = swipeGain();
        if (vol <= 0.003f) return;

        int idx = Math.max(0, Math.min(swipeSoundIds.length - 1, swipeProfile));
        int soundId = swipeSoundIds[idx];
        SoundPool pool = soundPool;
        if (pool != null && soundId != 0) {
            try {
                pool.play(soundId, vol, vol, 1, 0, 1.0f);
            } catch (Exception ignored) {}
        }
    }

    public void playSwipeDeleteSound() {
        if (!prefs.isSwipeSoundEnabled()) return;
        int swipeProfile = prefs.getSwipeSoundProfile();
        if (swipeProfile == KeyboardPreferences.SWIPE_SOUND_SILENT) return;

        float vol = swipeGain() * 0.75f;
        if (vol <= 0.003f) return;

        int idx = Math.max(0, Math.min(swipeSoundIds.length - 1, swipeProfile));
        int soundId = swipeSoundIds[idx];
        SoundPool pool = soundPool;
        if (pool != null && soundId != 0) {
            try {
                pool.play(soundId, vol, vol, 1, 0, 0.82f);
            } catch (Exception ignored) {}
        }
    }

    public void playLanguageSwitchSound() {
        playSwipeUpSound();
    }

    private static String getProfileDisplayNameAr(int profile) {
        switch (profile) {
            case KeyboardPreferences.SOUND_PROFILE_BB_CLASSIC:
                return "طرقة كلاسيكية عميقة (Classic Deep Thock)";
            case KeyboardPreferences.SOUND_PROFILE_BB_Q10_SOFT:
                return "طرقة عميقة دافئة (Warm Deep Tap)";
            case KeyboardPreferences.SOUND_PROFILE_GBOARD_POP:
                return "فقاعة ماء صاعدة (Water Pop)";
            case KeyboardPreferences.SOUND_PROFILE_MECHANICAL:
                return "كيبورد ميكانيكي مزدوج (Mechanical Click-Clack)";
            case KeyboardPreferences.SOUND_PROFILE_IOS_TICK:
                return "تكة كريستالية حادة (Crisp Tick)";
            case 6:
                return "آلة كاتبة (Typewriter)";
            case 7:
                return "طرقة خشبية دافئة (Wooden Tap)";
            case 8:
                return "قطرة ماء (Water Drop)";
            case 9:
                return "كريستال ناعم (Soft Glass)";
            case 10:
                return "الطرقة الأصلية (Original Recorded Tap)";
            case KeyboardPreferences.SOUND_PROFILE_CREAMY_THOCK:
                return "طرقة ميكانيكية عميقة (Creamy Thock)";
            case KeyboardPreferences.SOUND_PROFILE_BLUE_CLICKY:
                return "مفتاح أزرق متكتك (Blue Clicky)";
            case KeyboardPreferences.SOUND_PROFILE_SILENT_TACTILE:
                return "لمسة صامتة ناعمة (Silent Tactile)";
            case KeyboardPreferences.SOUND_PROFILE_TYPEWRITER:
                return "آلة كاتبة مع جرس (Mechanical Typewriter)";
            case KeyboardPreferences.SOUND_PROFILE_CLICKY:
                return "ميكانيكي كليكي (Clicky Switch)";
            case KeyboardPreferences.SOUND_PROFILE_CLICKY_DEEP:
                return "كليكي عميق (Deep Clicky)";
            case KeyboardPreferences.SOUND_PROFILE_SYSTEM:
                return "صوت نظام أندرويد (System Default)";
            default:
                return "طرقة كلاسيكية عميقة";
        }
    }

    private static String getSwipeProfileDisplayNameAr(int swipeProfile) {
        switch (swipeProfile) {
            case KeyboardPreferences.SWIPE_SOUND_BB_AIR_FLICK:
                return "انطلاقة هوائية خفيفة (Air Flick)";
            case KeyboardPreferences.SWIPE_SOUND_VELVET_BRUSH:
                return "تموج مخملي ناعم (Velvet Shimmer)";
            case KeyboardPreferences.SWIPE_SOUND_MICRO_THOCK:
                return "نبضة مزدوجة سريعة (Double Pulse)";
            case KeyboardPreferences.SWIPE_SOUND_PAPER_SWIPE:
                return "انزلاق رنان حديث (Harmonic Glide)";
            case KeyboardPreferences.SWIPE_SOUND_SOFT_WHOOSH:
                return "موجة دافئة منحنية (Warm Whoosh)";
            case 6:
                return "رنين زجاجي (Glass Ping)";
            case 7:
                return "حفيف ورقة (Paper Swish)";
            case 8:
                return "فقاعة صاعدة (Bubble Rise)";
            case 9:
                return "ثلاث نقرات سريعة (Triple Tick)";
            case 10:
                return "الحفيف الأصلي (Original Recorded Swish)";
            case KeyboardPreferences.SWIPE_SOUND_SILENT:
                return "صامت للسحب فقط (Silent Swipe)";
            default:
                return "انطلاقة هوائية خفيفة";
        }
    }

    private static String localized(String full) {
        if (java.util.Locale.getDefault().getLanguage().startsWith("ar")) return full;
        int a = full.indexOf('('), b = full.lastIndexOf(')');
        return (a >= 0 && b > a) ? full.substring(a + 1, b) : "Classic Deep Thock";
    }

    public static String getProfileDisplayName(int profile) {
        return localized(getProfileDisplayNameAr(profile));
    }

    public static String getSwipeProfileDisplayName(int swipeProfile) {
        return localized(getSwipeProfileDisplayNameAr(swipeProfile));
    }

    private static void deleteTree(File f) {
        File[] children = f.listFiles();
        if (children != null) for (File c : children) deleteTree(c);
        f.delete();
    }
}
