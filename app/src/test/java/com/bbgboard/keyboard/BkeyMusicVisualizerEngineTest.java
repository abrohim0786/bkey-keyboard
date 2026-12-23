package com.bbgboard.keyboard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class BkeyMusicVisualizerEngineTest {

    @Test
    public void parseFftHandlesNullEmptyAndShortArraysSafely() {
        float[] bands = new float[BkeyMusicVisualizerEngine.BAND_COUNT];
        float[] bmt = new float[3];

        BkeyMusicVisualizerEngine.parseFftMagnitudeBands(null, 75, bands, bmt);
        assertAllZero(bands, bmt);

        BkeyMusicVisualizerEngine.parseFftMagnitudeBands(new byte[0], 75, bands, bmt);
        assertAllZero(bands, bmt);

        BkeyMusicVisualizerEngine.parseFftMagnitudeBands(new byte[]{10, 20, 30}, 75, bands, bmt);
        assertAllZero(bands, bmt);
    }

    @Test
    public void parseFftNormalizesValidBandsAndBmtWithinUnitRange() {
        byte[] fft = new byte[64];
        fft[0] = 127; // DC component (should be skipped)
        fft[1] = -128;
        for (int i = 2; i < fft.length; i += 2) {
            fft[i] = (byte) (i < 16 ? 90 : (i < 38 ? 55 : 30));
            fft[i + 1] = (byte) (i < 16 ? 60 : 25);
        }

        float[] bands = new float[BkeyMusicVisualizerEngine.BAND_COUNT];
        float[] bmt = new float[3];
        BkeyMusicVisualizerEngine.parseFftMagnitudeBands(fft, 75, bands, bmt);

        for (float v : bands) {
            assertFalse(Float.isNaN(v));
            assertTrue("Expected band in [0,1], got " + v, v >= 0f && v <= 1f);
        }
        for (float v : bmt) {
            assertFalse(Float.isNaN(v));
            assertTrue("Expected BMT in [0,1], got " + v, v >= 0f && v <= 1f);
        }
        assertTrue("Expected bass > treble for bass-heavy FFT", bmt[0] > bmt[2]);
    }

    @Test
    public void fallbackBeatFrameProducesValidUnitRangeWithoutNaN() {
        float[] bands = new float[BkeyMusicVisualizerEngine.BAND_COUNT];
        float[] bmt = new float[3];

        BkeyMusicVisualizerEngine.computeFallbackBeatFrame(1.25f, 80, bands, bmt);
        float sum = 0f;
        for (float v : bands) {
            assertFalse(Float.isNaN(v));
            assertTrue(v >= 0f && v <= 1f);
            sum += v;
        }
        assertTrue("Expected non-zero animated beat energy", sum > 0.1f);
        for (float v : bmt) {
            assertFalse(Float.isNaN(v));
            assertTrue(v >= 0f && v <= 1f);
        }

        BkeyMusicVisualizerEngine.computeFallbackBeatFrame(Float.NaN, 80, bands, bmt);
        for (float v : bands) {
            assertFalse(Float.isNaN(v));
            assertTrue(v >= 0f && v <= 1f);
        }
    }

    private static void assertAllZero(float[] bands, float[] bmt) {
        for (float v : bands) assertEquals(0f, v, 0.0001f);
        for (float v : bmt) assertEquals(0f, v, 0.0001f);
    }
}
