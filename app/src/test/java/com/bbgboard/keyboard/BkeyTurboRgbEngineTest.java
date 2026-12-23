package com.bbgboard.keyboard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class BkeyTurboRgbEngineTest {

    @Test
    public void idleEngineStaysAtZeroAndBaseSpeed() {
        BkeyTurboRgbEngine engine = new BkeyTurboRgbEngine();
        assertEquals(0f, engine.step(1000L), 0.0001f);
        assertEquals(1.0f, engine.getSpeedMultiplier(), 0.0001f);
        assertFalse(engine.isActive());
    }

    @Test
    public void rapidTypingRampsEnergyAndSpeedWithinBounds() {
        BkeyTurboRgbEngine engine = new BkeyTurboRgbEngine();
        engine.setSensitivity(BkeyTurboRgbEngine.SENSITIVITY_OVERDRIVE);
        long t = 1000L;
        for (int i = 0; i < 20; i++) {
            t += 75L; // ~13.3 KPS rapid burst
            engine.recordKeyPress(t);
        }
        float energy = engine.getEnergy();
        assertTrue("Expected high energy after rapid burst, got " + energy, energy > 0.7f);
        assertTrue("Expected energy <= 1.0, got " + energy, energy <= 1.0f);
        float mult = engine.getSpeedMultiplier();
        assertTrue("Expected speed multiplier > 2.0, got " + mult, mult > 2.0f);
        assertTrue("Expected speed multiplier <= 2.6, got " + mult, mult <= 2.6f);
        assertTrue(engine.isActive());
        assertTrue(engine.getWpm() > 0);
    }

    @Test
    public void energyDecaysCleanlyToZeroWhenIdle() {
        BkeyTurboRgbEngine engine = new BkeyTurboRgbEngine();
        long t = 5000L;
        for (int i = 0; i < 15; i++) {
            t += 80L;
            engine.recordKeyPress(t);
        }
        assertTrue(engine.getEnergy() > 0.3f);

        for (int i = 0; i < 40; i++) {
            t += 100L; // 4 seconds total idle
            engine.step(t);
        }
        assertEquals(0f, engine.getEnergy(), 0.001f);
        assertEquals(1.0f, engine.getSpeedMultiplier(), 0.001f);
        assertFalse(engine.isActive());
    }

    @Test
    public void sensitivityScalingOrdersChillBelowBalancedBelowOverdrive() {
        BkeyTurboRgbEngine chill = new BkeyTurboRgbEngine();
        chill.setSensitivity(BkeyTurboRgbEngine.SENSITIVITY_CHILL);
        BkeyTurboRgbEngine balanced = new BkeyTurboRgbEngine();
        balanced.setSensitivity(BkeyTurboRgbEngine.SENSITIVITY_BALANCED);
        BkeyTurboRgbEngine overdrive = new BkeyTurboRgbEngine();
        overdrive.setSensitivity(BkeyTurboRgbEngine.SENSITIVITY_OVERDRIVE);

        long t = 1000L;
        for (int i = 0; i < 7; i++) {
            t += 200L; // ~5 KPS moderate cadence
            chill.recordKeyPress(t);
            balanced.recordKeyPress(t);
            overdrive.recordKeyPress(t);
        }
        assertTrue("Expected chill < balanced", chill.getEnergy() < balanced.getEnergy());
        assertTrue("Expected balanced < overdrive", balanced.getEnergy() < overdrive.getEnergy());
    }

    @Test
    public void blendWarmColorAndBadInputsStayFinite() {
        BkeyTurboRgbEngine engine = new BkeyTurboRgbEngine();
        assertEquals(0f, engine.step(-100L), 0.0001f);
        engine.recordKeyPress(-50L);
        assertFalse(Float.isNaN(engine.getEnergy()));
        assertFalse(Float.isInfinite(engine.getSpeedMultiplier()));

        int base = 0xFF00F0FF;
        assertEquals(base, BkeyTurboRgbEngine.blendWarmColor(base, 0f));
        int hot = BkeyTurboRgbEngine.blendWarmColor(base, 1f);
        assertEquals(0xFF, (hot >>> 24) & 0xFF);
        assertTrue("Expected warm red channel > 200", ((hot >>> 16) & 0xFF) > 200);
        assertEquals(base, BkeyTurboRgbEngine.blendWarmColor(base, Float.NaN));
    }
}
