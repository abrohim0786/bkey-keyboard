package com.bbgboard.keyboard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class BkeyParticleFxEngineTest {

    @Test
    public void styleOffSpawnsNothing() {
        BkeyParticleFxEngine engine = new BkeyParticleFxEngine();
        engine.spawn(100f, 100f, BkeyParticleFxEngine.STYLE_OFF, 100, 0xFF00F0FF, 2f);
        assertEquals(0, engine.getActiveCount());
        assertFalse(engine.step(0.016f, 2f));
    }

    @Test
    public void poolNeverExceedsMaxParticles() {
        BkeyParticleFxEngine engine = new BkeyParticleFxEngine();
        for (int i = 0; i < 40; i++) {
            engine.spawn(100f + i, 200f, BkeyParticleFxEngine.STYLE_NEON_SPARKS, 100, 0xFF00F0FF, 2f);
        }
        assertTrue(engine.getActiveCount() <= BkeyParticleFxEngine.MAX_PARTICLES);
        assertEquals(BkeyParticleFxEngine.MAX_PARTICLES, engine.getActiveCount());
    }

    @Test
    public void allPresetsExpireCleanlyToZeroActiveParticles() {
        int[] styles = {
            BkeyParticleFxEngine.STYLE_NEON_SPARKS,
            BkeyParticleFxEngine.STYLE_CYBER_CONFETTI,
            BkeyParticleFxEngine.STYLE_SNOW_GLOW,
            BkeyParticleFxEngine.STYLE_FIRE_EMBERS,
            BkeyParticleFxEngine.STYLE_SAKURA_PETALS,
            BkeyParticleFxEngine.STYLE_LIQUID_RIPPLE
        };
        for (int style : styles) {
            BkeyParticleFxEngine engine = new BkeyParticleFxEngine();
            engine.spawn(150f, 180f, style, 80, 0xFF38BDF8, 1.5f);
            assertTrue("Expected particles spawned for style " + style, engine.getActiveCount() > 0);
            for (int f = 0; f < 100; f++) {
                engine.step(0.032f, 1.5f);
            }
            assertEquals("Expected all particles expired for style " + style, 0, engine.getActiveCount());
        }
    }

    @Test
    public void dtClampingPreventsRunawayDisplacement() {
        BkeyParticleFxEngine clamped = new BkeyParticleFxEngine();
        BkeyParticleFxEngine huge = new BkeyParticleFxEngine();
        clamped.spawn(100f, 100f, BkeyParticleFxEngine.STYLE_NEON_SPARKS, 70, 0xFF00F0FF, 1f);
        huge.spawn(100f, 100f, BkeyParticleFxEngine.STYLE_NEON_SPARKS, 70, 0xFF00F0FF, 1f);

        clamped.step(BkeyParticleFxEngine.MAX_DT_SEC, 1f);
        huge.step(10.0f, 1f);

        assertEquals(clamped.getActiveCount(), huge.getActiveCount());
        for (int i = 0; i < clamped.getActiveCount(); i++) {
            assertEquals(clamped.x[i], huge.x[i], 0.0001f);
            assertEquals(clamped.y[i], huge.y[i], 0.0001f);
        }
    }

    @Test
    public void liquidRippleExpandsRadiusWithoutDriftingCenter() {
        BkeyParticleFxEngine engine = new BkeyParticleFxEngine();
        engine.spawn(220f, 140f, BkeyParticleFxEngine.STYLE_LIQUID_RIPPLE, 90, 0xFFFF00AA, 1f);
        assertTrue(engine.getActiveCount() >= 1);
        float startRadius = engine.size[0];
        engine.step(0.032f, 1f);
        assertEquals(220f, engine.x[0], 0.0001f);
        assertEquals(140f, engine.y[0], 0.0001f);
        assertTrue(engine.size[0] > startRadius);
    }
}
