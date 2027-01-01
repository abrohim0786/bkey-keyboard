package com.bbgboard.keyboard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.TextView;
import java.lang.reflect.Field;
import java.util.Collections;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;

/** A wide screen shows the settings list beside the open page; a phone keeps one page at a time. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class SettingsTwoPanesTest {

    private static final String PHONE = "en-rUS-sw411dp-w411dp-h843dp-port-mdpi";
    private static final String TABLET = "en-rUS-sw800dp-w800dp-h1280dp-port-mdpi";
    private static final String TABLET_SIDEWAYS = "en-rUS-sw800dp-w1280dp-h800dp-land-mdpi";

    private ActivityController<MainActivity> c;

    @Before
    public void bkeyIsTheKeyboard() {
        Context app = RuntimeEnvironment.getApplication();
        InputMethodInfo bkey = new InputMethodInfo(app.getPackageName(), BlackBerryImeService.class.getName(), "bkey", null);
        Shadows.shadowOf((InputMethodManager) app.getSystemService(Context.INPUT_METHOD_SERVICE))
                .setEnabledInputMethodInfoList(Collections.singletonList(bkey));
        Settings.Secure.putString(app.getContentResolver(), Settings.Secure.DEFAULT_INPUT_METHOD, bkey.getId());
    }

    private void open(String screen, String page) {
        RuntimeEnvironment.setQualifiers(screen);
        Intent i = new Intent(Intent.ACTION_MAIN);
        if (page != null) i.putExtra(MainActivity.EXTRA_OPEN_SCREEN, page);
        c = Robolectric.buildActivity(MainActivity.class, i).setup();
        ShadowLooper.idleMainLooper();
    }

    private void turn(String screen) {
        RuntimeEnvironment.setQualifiers(screen);
        c.configurationChange(RuntimeEnvironment.getApplication().getResources().getConfiguration());
        ShadowLooper.idleMainLooper();
    }

    private ViewGroup frame(String name) throws Exception {
        Field f = MainActivity.class.getDeclaredField(name);
        f.setAccessible(true);
        return (ViewGroup) f.get(c.get());
    }

    private static TextView find(View v, String text) {
        if (v instanceof TextView && text.contentEquals(((TextView) v).getText())) return (TextView) v;
        if (v instanceof ViewGroup) {
            for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) {
                TextView t = find(((ViewGroup) v).getChildAt(i), text);
                if (t != null) return t;
            }
        }
        return null;
    }

    private void tap(String frame, String title) throws Exception {
        View v = find(frame(frame), title);
        assertNotNull(title, v);
        while (!v.hasOnClickListeners()) v = (View) v.getParent();
        v.performClick();
        ShadowLooper.idleMainLooper();
    }

    /** What is open: the list beside the page or not, and a text of the page. */
    private void check(boolean list, String onPage) throws Exception {
        assertEquals(list, frame("listFrame").getVisibility() == View.VISIBLE);
        assertEquals(list, find(frame("listFrame"), "bkey settings") != null
                || find(frame("listFrame"), "bkey Plus settings") != null);
        assertNotNull(onPage, find(frame("mainFrame"), onPage));
    }

    private void back() {
        c.get().onBackPressed();
        ShadowLooper.idleMainLooper();
    }

    @Test
    public void aPhoneKeepsOnePage() throws Exception {
        open(PHONE, null);
        check(false, "Sound & vibration");
        tap("mainFrame", "Preferences");
        check(false, "Auto-capitalize sentences");
        assertNull(find(frame("mainFrame"), "Sound & vibration"));
        back();
        check(false, "Sound & vibration");
        back();
        assertTrue(c.get().isFinishing());
    }

    @Test
    public void aTabletSidewaysShowsTheListBesideThePage() throws Exception {
        open(TABLET_SIDEWAYS, null);
        check(true, "Add language");
        tap("listFrame", "About & backup");
        check(true, "Backup & restore");
        tap("mainFrame", "Backup & restore");
        check(true, "Back up now");
        back();                                       // from a page deeper: to its own page
        check(true, "Error log");
        assertTrue(!c.get().isFinishing());
        back();                                       // from a page of the list: out
        assertTrue(c.get().isFinishing());
    }

    @Test
    public void theOpenPageStaysWhenTheTabletTurns() throws Exception {
        open(TABLET, null);
        tap("mainFrame", "Preferences");
        View page = frame("mainFrame").getChildAt(0);
        turn(TABLET_SIDEWAYS);
        check(true, "Auto-capitalize sentences");
        assertEquals("not built again", page, frame("mainFrame").getChildAt(0));
        turn(TABLET);
        check(false, "Auto-capitalize sentences");
        assertEquals("not built again", page, frame("mainFrame").getChildAt(0));
        back();
        check(false, "Sound & vibration");
    }

    @Test
    public void withNothingOpenedTurningBackShowsTheList() throws Exception {
        open(TABLET, null);
        turn(TABLET_SIDEWAYS);
        check(true, "Add language");
        turn(TABLET);
        check(false, "Sound & vibration");
        back();
        assertTrue(c.get().isFinishing());
    }

    @Test
    public void theKeyboardOpensItsPageBesideTheList() throws Exception {
        open(TABLET_SIDEWAYS, "themes");
        check(true, "Key shape");
    }

    @Test
    public void searchOpensBesideTheListAndBackReturnsToIt() throws Exception {
        open(TABLET_SIDEWAYS, null);
        Field q = MainActivity.class.getDeclaredField("settingsSearchQuery");
        q.setAccessible(true);
        q.set(c.get(), "vibration");
        java.lang.reflect.Method m = MainActivity.class.getDeclaredMethod("openSettingsSearchScreen");
        m.setAccessible(true);
        m.invoke(c.get());
        check(true, "Search settings");
        tap("mainFrame", "Enable vibration on touch");
        check(true, "Enable sound");
        back();
        check(true, "Search settings");
        back();
        assertTrue(c.get().isFinishing());
    }
}
