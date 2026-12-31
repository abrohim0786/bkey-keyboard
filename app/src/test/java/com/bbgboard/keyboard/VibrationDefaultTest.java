package com.bbgboard.keyboard;

import static org.junit.Assert.assertEquals;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class VibrationDefaultTest {

    @Test
    public void untouchedSliderIsThePhonesOwnAndAChosenValueStays() {
        KeyboardPreferences prefs = new KeyboardPreferences(RuntimeEnvironment.getApplication());
        assertEquals(0, prefs.getVibrationMs());
        prefs.setVibrationMs(26);
        assertEquals(26, prefs.getVibrationMs());
        prefs.setVibrationMs(0);   // "System default" chosen on the slider
        assertEquals(0, prefs.getVibrationMs());
        prefs.setVibrationMs(12);
        assertEquals(12, prefs.getVibrationMs());
    }

    @Test
    public void touchVibrationTurnedOffOnThePhoneIsFollowedUntilAStrengthIsChosen() {
        android.content.Context context = RuntimeEnvironment.getApplication();
        android.provider.Settings.System.putInt(context.getContentResolver(),
                android.provider.Settings.System.HAPTIC_FEEDBACK_ENABLED, 0);
        KeyboardPreferences prefs = new KeyboardPreferences(context);
        assertEquals(0, prefs.getVibrationMs());
        prefs.setVibrationMs(24);
        assertEquals(24, prefs.getVibrationMs());
    }
}
