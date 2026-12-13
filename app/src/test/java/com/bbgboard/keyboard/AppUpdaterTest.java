package com.bbgboard.keyboard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class AppUpdaterTest {

    @Test
    public void betasComeBeforeTheirFinalVersion() {
        long beta1 = AppUpdater.keyFromTag("v336.0-beta1");
        long beta2 = AppUpdater.keyFromTag("v336.0-beta2");
        long fin = AppUpdater.keyFromTag("v336.0");
        long prev = AppUpdater.keyFromTag("v335.0");
        long next = AppUpdater.keyFromTag("v337.0-beta1");
        assertTrue(prev < beta1);
        assertTrue(beta1 < beta2);
        assertTrue(beta2 < fin);
        assertTrue(fin < next);
    }

    @Test
    public void otherTagsAreIgnored() {
        for (String t : new String[]{null, "", "336.0", "v336", "v336.1", "v336.0-rc1", "v336.0-beta0",
                "v336.0-beta99", "beta-336", "v336.0-beta1-full", " v336.0 x"}) {
            assertEquals(String.valueOf(t), -1, AppUpdater.keyFromTag(t));
            assertNull(String.valueOf(t), AppUpdater.assetNameFor(t, true));
        }
    }

    @Test
    public void assetNamesMatchTheWorkflow() {
        assertEquals("bkey-plus-v336.apk", AppUpdater.assetNameFor("v336.0", true));
        assertEquals("bkey-v336.apk", AppUpdater.assetNameFor("v336.0", false));
        assertEquals("bkey-plus-v336-beta2.apk", AppUpdater.assetNameFor("v336.0-beta2", true));
        assertEquals("bkey-v336-beta2.apk", AppUpdater.assetNameFor("v336.0-beta2", false));
    }

    @Test
    public void thisBuildIsAFinalBuild() {
        // Normal builds never carry a beta number; only the Beta workflow sets it.
        assertEquals(0, BuildConfig.BETA_NUMBER);
        assertEquals(AppUpdater.versionKey(BuildConfig.VERSION_CODE, 0), AppUpdater.installedKey());
    }
}
