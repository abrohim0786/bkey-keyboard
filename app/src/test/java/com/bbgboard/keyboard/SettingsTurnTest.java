package com.bbgboard.keyboard;

import static org.junit.Assert.assertEquals;

import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.view.View;
import java.lang.reflect.Field;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;

/** The settings turn with a tablet and stay upright on a phone; wide screens keep the pages in the middle. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class SettingsTurnTest {

    private ActivityController<MainActivity> c;

    private void check(int orientation, int side) throws Exception {
        assertEquals(orientation, c.get().getRequestedOrientation());
        Field f = MainActivity.class.getDeclaredField("mainFrame");
        f.setAccessible(true);
        View page = (View) f.get(c.get());
        assertEquals(side, page.getPaddingLeft());
        assertEquals(side, page.getPaddingRight());
    }

    private void open(String qualifiers) {
        RuntimeEnvironment.setQualifiers(qualifiers);
        c = Robolectric.buildActivity(MainActivity.class, new Intent(Intent.ACTION_MAIN)).setup();
    }

    @Test
    public void phone() throws Exception {
        open("sw411dp-w411dp-h843dp-port-mdpi");
        check(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, 0);
    }

    @Test
    public void tabletTurned() throws Exception {
        open("sw800dp-w800dp-h1280dp-port-mdpi");
        check(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, 0);
        RuntimeEnvironment.setQualifiers("sw800dp-w1280dp-h800dp-land-mdpi");
        c.configurationChange(RuntimeEnvironment.getApplication().getResources().getConfiguration());
        check(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, 220);
    }

    @Test
    public void foldableClosed() throws Exception {
        open("sw674dp-w674dp-h841dp-port-mdpi");
        check(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, 0);
        RuntimeEnvironment.setQualifiers("sw411dp-w411dp-h960dp-port-mdpi");
        c.configurationChange(RuntimeEnvironment.getApplication().getResources().getConfiguration());
        check(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, 0);
    }
}
