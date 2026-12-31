package com.bbgboard.keyboard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.Context;
import android.content.pm.PackageInfo;
import android.view.View;
import java.lang.reflect.Method;
import java.util.Arrays;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;

/** The four rows' height at 100%: made for each screen on a new install, unchanged on an upgrade. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class ScreenHeightTest {

    private static final String[] SCREENS = {
            "sw340dp-w340dp-h680dp-port-xhdpi", "sw360dp-w360dp-h780dp-port-xxhdpi",
            "sw399dp-w399dp-h860dp-port-xxhdpi", "sw443dp-w443dp-h700dp-port-450dpi",
            "sw340dp-w680dp-h340dp-land-xhdpi", "sw360dp-w780dp-h360dp-land-xxhdpi",
            "sw443dp-w700dp-h443dp-land-450dpi",
            "sw700dp-w700dp-h850dp-port-420dpi", "sw700dp-w850dp-h700dp-land-420dpi",
            "sw800dp-w800dp-h1280dp-port-xhdpi"};
    /** Row pitch times four that these screens should show, in dp. */
    private static final float[] NEW = {192, 201, 201, 234, 154, 158, 167, 222, 222, 265};

    private static float keys(String screen, boolean newInstall, float percent) throws Exception {
        RuntimeEnvironment.setQualifiers(screen);
        Activity a = Robolectric.buildActivity(Activity.class).setup().get();
        a.getSharedPreferences("bb_keyboard_settings_v7", Context.MODE_PRIVATE).edit().clear()
                .putBoolean("height_by_screen", newInstall).commit();
        KeyboardPreferences prefs = new KeyboardPreferences(a);
        prefs.setEnabledLanguages(Arrays.asList("en"));
        if (percent != 1f) prefs.setKeyboardScale(percent * KeyboardPreferences.DEFAULT_KEYBOARD_SCALE);
        BlackBerryKeyboardView v = new BlackBerryKeyboardView(a, prefs, new SoundController(a, prefs));
        android.util.DisplayMetrics m = a.getResources().getDisplayMetrics();
        v.measure(View.MeasureSpec.makeMeasureSpec(m.widthPixels, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(m.heightPixels, View.MeasureSpec.AT_MOST));
        float h = 0f;
        for (String name : new String[] {"getKeyRowHeight", "getBottomRowHeight"}) {
            Method f = BlackBerryKeyboardView.class.getDeclaredMethod(name);
            f.setAccessible(true);
            h += (Float) f.invoke(v) * (name.equals("getKeyRowHeight") ? 3 : 1);
        }
        return h / m.density;
    }

    @Test
    public void newInstallSuitsEachScreen() throws Exception {
        for (int i = 0; i < SCREENS.length; i++) {
            float now = keys(SCREENS[i], true, 1f);
            if (!SCREENS[i].contains("land")) assertEquals(SCREENS[i], NEW[i], now, 1.5f);
            else assertTrue(SCREENS[i] + " " + now, now <= NEW[i] + 1.5f);
        }
    }

    @Test
    public void upgradeKeepsOneHeight() throws Exception {
        for (String s : SCREENS) {
            if (s.contains("land")) continue;
            assertEquals(s, (52f * 3 + 50f) * KeyboardPreferences.DEFAULT_KEYBOARD_SCALE, keys(s, false, 1f), 1f);
        }
    }

    @Test
    public void percentCountsFromTheScreensOwnHeight() throws Exception {
        for (String s : new String[] {SCREENS[1], SCREENS[3], SCREENS[7]}) {
            assertEquals(s, keys(s, true, 1f) * 0.9f, keys(s, true, 0.9f), 1f);
        }
    }

    @Test
    public void smallestSizeStaysTappableSideways() throws Exception {
        for (String s : new String[] {SCREENS[5], SCREENS[6]}) {
            assertTrue(s, keys(s, true, 0.62f) / 4f >= 26f);
        }
    }

    @Test
    public void onlyAFreshInstallGetsIt() throws Exception {
        Context c = RuntimeEnvironment.getApplication();
        PackageInfo pi = Shadows.shadowOf(c.getPackageManager()).getInternalMutablePackageInfo(c.getPackageName());
        for (boolean upgrade : new boolean[] {true, false}) {
            c.getSharedPreferences("bb_keyboard_settings_v7", Context.MODE_PRIVATE).edit().clear().commit();
            pi.firstInstallTime = 1000L;
            pi.lastUpdateTime = upgrade ? 2000L : 1000L;
            KeyboardPreferences prefs = new KeyboardPreferences(c);
            assertFalse(prefs.isHeightByScreen());
            prefs.autoSetupLanguagesOnFirstRun(c);
            assertEquals(!upgrade, prefs.isHeightByScreen());
        }
    }
}
